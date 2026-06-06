package crquant.sdk

import crquant.data.{Bar, SampleData, TimeSeries}
import java.time.Instant
import munit.FunSuite

class StrategySdkR4Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("history Minute returns intraday bars when minute feed present"):
    val daily  = SampleData.dailyBars("TEST", day, days = 5, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 120, seed = 2L)
    val barData = new PortfolioBarData(
      Map("TEST" -> daily),
      Map("TEST" -> minute),
      None,
    )
    barData.setDay(day)
    val closes = barData.history("TEST", BarField.Close, 30, Frequency.Minute)
    assertEquals(closes.length, 30)
    assert(closes.forall(_ > 0))

  test("history Minute empty without minute feed"):
    val daily = SampleData.dailyBars("TEST", day, days = 3, seed = 1L)
    val barData = new PortfolioBarData(Map("TEST" -> daily), Map.empty, None)
    barData.setDay(day)
    assert(barData.history("TEST", BarField.Close, 10, Frequency.Minute).isEmpty)

  test("MinuteBarStore loads csv from data/minute"):
    val root = java.nio.file.Files.createTempDirectory("sdk-r4-minute")
    val data = root.resolve("data")
    val dir  = data.resolve("minute")
    java.nio.file.Files.createDirectories(dir)
    val series = SampleData.minuteBars("000001", day, minutes = 60, seed = 3L)
    crquant.data.DataLoader.writeCsv(dir.resolve("000001.csv"), series)
    val loaded = MinuteBarStore.loadOptional(data, Seq("000001", "000002"))
    assertEquals(loaded.size, 1)
    assertEquals(loaded("000001").length, 60)

  test("sourceStale when hash differs"):
    val h1 = crquant.script.StrategySourceStore.hash("def a = 1")
    val h2 = crquant.script.StrategySourceStore.hash("def a = 2")
    assert(h1 != h2)
