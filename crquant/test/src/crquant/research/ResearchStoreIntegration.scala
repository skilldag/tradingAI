package crquant.research

import crquant.backtest.{PerformanceStats, Side}
import crquant.selection.{PortfolioBacktestResult, PortfolioTrade}
import java.nio.file.Files
import java.time.Instant
import munit.FunSuite

class ResearchStoreIntegration extends FunSuite:

  test("append backtest run list get curve update note delete"):
    val dataRoot = Files.createTempDirectory("crq-research")
    val params   = RunParams(pool = "test", topK = 2, lookbackDays = 20, factorId = "momentum")
    val stats    = PerformanceStats(0.1, 0.08, 0.5, 0.05, 3)
    val result   = PortfolioBacktestResult(
      equityCurve = Vector(100000.0, 101000.0, 102000.0),
      equityTimes = Vector(
        Instant.parse("2023-01-02T00:00:00Z"),
        Instant.parse("2023-01-03T00:00:00Z"),
        Instant.parse("2023-01-04T00:00:00Z"),
      ),
      rebalanceLog = Vector.empty,
      trades = Vector.empty,
      stats = stats,
    )
    val run = ResearchStore.appendBacktest(
      dataRoot,
      params,
      result,
      result.equityTimes,
      trades = Vector(
        PortfolioTrade("600519", Instant.parse("2023-01-03T00:00:00Z"), Side.Buy, 100, 1680.0, 50.4)
      ),
      strategyId = Some("momentum_top10"),
    )
    assert(run.id.startsWith("run_"))
    assert(run.stats.exists(_.totalReturn == 0.1))

    val listed = ResearchStore.list(dataRoot)
    assertEquals(listed.size, 1)
    assertEquals(listed.head.id, run.id)

    val got = ResearchStore.get(dataRoot, run.id)
    assert(got.isDefined)

    val curve = ResearchStore.getCurve(dataRoot, run.id)
    assert(curve.exists(_.values.size == 3))
    assert(curve.exists(_.dates == Vector("2023-01-02", "2023-01-03", "2023-01-04")))

    val trades = ResearchStore.getTrades(dataRoot, run.id)
    assert(trades.exists(_.trades.head.symbol == "600519"))
    assertEquals(run.strategyId, Some("momentum_top10"))

    assert(ResearchStore.updateNote(dataRoot, run.id, "lookback 20 不错").isRight)
    assertEquals(ResearchStore.get(dataRoot, run.id).map(_.note), Some("lookback 20 不错"))

    assert(ResearchStore.delete(dataRoot, run.id))
    assert(ResearchStore.list(dataRoot).isEmpty)
    assert(ResearchStore.getCurve(dataRoot, run.id).isEmpty)
