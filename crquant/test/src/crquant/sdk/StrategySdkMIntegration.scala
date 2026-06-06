package crquant.sdk

import crquant.data.{AShareCostConfig, DataHub, SampleData}
import crquant.data.provider.MemoryFieldStore
import crquant.selection.MomentumFactor
import java.time.{Instant, LocalDate}
import munit.FunSuite

class StrategySdkMIntegration extends FunSuite:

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

  test("M portfolio bulk research and rankCrossSection"):
    val day   = start
    val dailyA = SampleData.dailyBars("AAA", day, days = 5, seed = 1L)
    val dailyB = SampleData.dailyBars("BBB", day, days = 5, seed = 2L)
    val ctx    = PortfolioStrategyContext()
    PortfolioBacktestLoop.run(
      new StrategyLifecycle:
        def handleBar(c: StrategyContext, data: BarData): Unit =
          assert(M.portfolio.cash(c) > 0)
          assert(M.portfolio.totalValue(c) > 0)
          assert(M.cash(c) == M.portfolio.cash(c))
          assert(M.portfolio.positions(c).isEmpty)
      ,
      ctx,
      Map("AAA" -> dailyA, "BBB" -> dailyB),
      None,
      topK = 2,
      cost = AShareCostConfig.Default,
    )

    val hub   = testHub()
    val syms  = Seq("AAA", "BBB")
    val endLd = startLd.plusDays(29)
    val day25 = startLd.plusDays(25)

    val mod = M.generalFeatureExtractor(
      syms,
      startLd,
      endLd,
      Seq("close_0", "close_5/close_0", "momentum"),
      lookback = 20,
    ).getOrElse(fail("generalFeatureExtractor"))
    assert(mod.data.rows.nonEmpty)
    assert(mod.data.rows.exists(_.features.contains("close_5/close_0")))

    val filtered = M.filter(mod.data, "close_0 > 0").getOrElse(fail("filter"))
    assert(filtered.data.rows.nonEmpty)

    val col    = "momentum_20"
    val ranked = M.rankCrossSection(mod.data, day25, col, topK = 1)
    assert(ranked.top(1).nonEmpty)

    val asOf = start.plus(java.time.Duration.ofDays(25))
    MomentumFactor(20).scoreFromStore(hub.store, ranked.top(1).head, asOf).foreach { score =>
      val rowScore = mod.data.rows
        .find(r => r.date == day25 && r.instrument == ranked.top(1).head)
        .flatMap(_.features.get(col))
      assert(rowScore.contains(score))
    }

    val json = SdkRegistry.apiDocJson
    assert(json.contains("generalFeatureExtractor"))
    assert(json.contains("portfolio"))
