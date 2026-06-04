package examples

import crquant.data.*
import java.nio.file.Files
import java.time.{Duration, Instant}

/** Phase 1：合成 AAPL 日线 → CSV → 读回 → 多频率对齐 */
object LoadBars:
  private val Start = Instant.parse("2022-01-03T00:00:00Z")

  def main(args: Array[String]): Unit =
    val dir  = DataLoader.defaultDataDir
    Files.createDirectories(dir)
    val path = dir.resolve("AAPL_daily.csv")

    val daily = SampleData.dailyBars("AAPL", Start, days = 504)
    DataLoader.writeCsv(path, daily)
    val loaded = DataLoader.loadCsv("AAPL", path)

    val minute           = SampleData.minuteBars("AAPL", Start, minutes = 120)
    val hourlyFromMinute = minute.resample(Duration.ofHours(1))
    val aligned          = hourlyFromMinute.align(hourlyFromMinute)

    println("=== crquant Phase 1: LoadBars ===")
    println(f"csv path:           $path")
    println(f"daily bars written: ${daily.length} loaded: ${loaded.length}")
    println(f"first close match:  ${daily.bars.head.close == loaded.bars.head.close}")
    println(f"minute -> hourly:   ${hourlyFromMinute.length} bars")
    println(f"align self ok:      ${aligned.bars.map(_.close) == hourlyFromMinute.bars.map(_.close)}")
