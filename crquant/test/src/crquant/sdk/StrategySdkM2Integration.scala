package crquant.sdk

import crquant.data.{AShareCostConfig, DataHub, SampleData}
import crquant.data.provider.MemoryFieldStore
import java.nio.file.Files
import java.time.{Instant, LocalDate}
import munit.FunSuite

class StrategySdkM2Integration extends FunSuite:

  private val start   = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  private def testHub(days: Int = 30): DataHub =
    val feeds = Map(
      "AAA" -> SampleData.dailyBars("AAA", start, days, seed = 1L),
      "BBB" -> SampleData.dailyBars("BBB", start, days, seed = 2L),
    )
    val cal   = MemoryFieldStore.calendarFromFeeds(feeds)
    val store = MemoryFieldStore.fromFeeds(cal, feeds)
    DataHub.forTest(cal, store)

  test("derived join and T.plot"):
    val hub   = testHub()
    val syms  = Seq("AAA", "BBB")
    val endLd = startLd.plusDays(29)
    val day25 = startLd.plusDays(25)

    val n1 = M.generalFeatureExtractor(syms, startLd, endLd, Seq("close_0", "close_10"))
      .getOrElse(fail("n1"))
    val rankCol = "rank(close_10/close_0)"
    val n2 = M.derivedFeatureExtractor(n1.data, Seq("close_10/close_0", rankCol))
      .getOrElse(fail("derived"))
    assert(n2.data.rows.exists(_.features.contains("close_10/close_0")))
    assert(n2.data.rows.exists(_.features.contains(rankCol)))

    val rankedDerived = M.rankCrossSection(n2.data, day25, rankCol, topK = 1)
    val rankedRatio   = M.rankCrossSection(n2.data, day25, "close_10/close_0", topK = 1)
    assert(rankedDerived.top(1) == rankedRatio.top(1))

    val extra = M.generalFeatureExtractor(syms, startLd, endLd, Seq("volume_0")).getOrElse(fail("vol"))
    val joined = M.join(n2.data, extra.data).getOrElse(fail("join"))
    assert(joined.data.rows.head.features.contains("volume_0"))

    M.join(n2.data, n1.data).left.foreach(e => assert(e.contains("column conflict")))

    val tmp    = Files.createTempDirectory("crquant-plot")
    val ctx    = PortfolioStrategyContext()
    ctx.setDataRoot(tmp, "test_strategy")
    val plotPath = T.plotEquity(ctx, Seq(startLd, startLd.plusDays(1)), Seq(1.0, 1.01))
      .getOrElse(fail("plot"))
    assert(Files.exists(plotPath))

    val json = SdkRegistry.apiDocJson
    assert(json.contains("derivedFeatureExtractor"))
    assert(json.contains("\"plot\""))
