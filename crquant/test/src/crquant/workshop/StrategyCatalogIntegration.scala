package crquant.workshop

import crquant.backtest.{PerformanceStats, Side}
import crquant.research.{ResearchStore, RunParams}
import crquant.selection.{PortfolioBacktestResult, PortfolioTrade}
import crquant.ui.StrategyBackend
import java.nio.file.Files
import java.time.Instant
import munit.FunSuite

class StrategyCatalogIntegration extends FunSuite:

  test("catalog list get runs trades and strategy filter"):
    assert(StrategyCatalog.get("momentum_top10").isDefined)
    val dataRoot = Files.createTempDirectory("crq-catalog")
    val params   = RunParams(pool = "watchlist", topK = 10, lookbackDays = 20, factorId = "momentum")
    val stats    = PerformanceStats(0.2, 0.15, 1.1, 0.1, 2)
    val t0       = Instant.parse("2024-01-02T00:00:00Z")
    val result   = PortfolioBacktestResult(
      equityCurve = Vector(100000.0, 110000.0, 120000.0),
      equityTimes = Vector(t0, t0.plusSeconds(86400), t0.plusSeconds(86400 * 2)),
      rebalanceLog = Vector.empty,
      trades = Vector(
        PortfolioTrade("600519", t0, Side.Buy, 100, 100.0, 3.0),
        PortfolioTrade("600519", t0.plusSeconds(86400), Side.Sell, 100, 110.0, 3.3),
      ),
      stats = stats,
    )
    val run = ResearchStore.appendBacktest(
      dataRoot,
      params,
      result,
      result.equityTimes,
      trades = result.trades,
      strategyId = Some("momentum_top10"),
      isDefault = true,
      projectTitle = "动量 Top10",
    )
    StrategyCatalog.linkDefaultRun(dataRoot, "momentum_top10", run)

    assertEquals(StrategyCatalog.defaultRunId(dataRoot, "momentum_top10"), Some(run.id))
    assert(StrategyCatalog.summaryKpi(dataRoot, "momentum_top10").exists(_.totalReturn == 0.2))

    val listed = ResearchStore.listByStrategy(dataRoot, "momentum_top10")
    assertEquals(listed.size, 1)
    assertEquals(listed.head.id, run.id)

    val trades = ResearchStore.getTrades(dataRoot, run.id)
    assert(trades.exists(_.trades.forall(_.symbol.nonEmpty)))

    val projectRoot = dataRoot.getParent.resolve(dataRoot.getFileName.toString + "-proj")
    Files.createDirectories(projectRoot.resolve("data"))
    Files.walk(dataRoot).filter(Files.isRegularFile(_)).forEach { src =>
      val rel = dataRoot.relativize(src)
      val dst = projectRoot.resolve("data").resolve(rel)
      Files.createDirectories(dst.getParent)
      Files.copy(src, dst)
    }

    val listJson = StrategyBackend.listJson(projectRoot)
    assert(listJson.contains("momentum_top10"))
    assert(listJson.contains(""""totalReturn":0.2""") || listJson.contains("0.2"))

    val getJson = StrategyBackend.getJson(projectRoot, "momentum_top10")
    assert(getJson.contains(""""ok":true"""))
    assert(getJson.contains(run.id))

    val runsJson = StrategyBackend.runsJson(projectRoot, "momentum_top10")
    assert(runsJson.contains(run.id))
