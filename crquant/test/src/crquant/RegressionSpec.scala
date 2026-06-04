package crquant

import crquant.backtest.Cerebro
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import crquant.dsl.def_strategy
import crquant.indicators.*
import crquant.live.{LiveEngine, RiskMonitor, SimulatedMarketFeed}
import crquant.optimize.{ParallelBacktest, ParamGrid, ParameterOptimizer}
import java.time.Instant
import munit.FunSuite

/** Phase 7 端到端回归：数据 → 指标 → 回测 → 并行 → 实盘模拟 */
class RegressionSpec extends FunSuite:

  test("full pipeline smoke"):
    val start  = Instant.parse("2022-01-03T00:00:00Z")
    val series = SampleData.dailyBars("REG", start, 120, seed = 77L)
    assert(series.length == 120)

    val closes = series.closes
    val sma20  = closes.sma(20)
    assert(!sma20.last.isNaN)

    val hand = Cerebro.run(series, SmaCross(5, 20, 50), commissionRate = 0.0)
    val dsl  = Cerebro.run(series, def_strategy.smaCross("REG", 5, 20, 50), commissionRate = 0.0)
    assertEquals(dsl.equityCurve, hand.equityCurve)
    assert(hand.equityCurve.nonEmpty)

    val feeds = Map("A" -> series, "B" -> SampleData.dailyBars("B", start, 120, seed = 88L))
    val par   = ParallelBacktest.run(feeds, SmaCross.forData(50), parallelism = 2)
    assertEquals(par.size, 2)

    val grid = ParamGrid(Seq(3, 5), Seq(10, 15))
    val ranked = ParameterOptimizer.gridSearch(series, grid, SmaCross.factory(50))
    assert(ranked.nonEmpty)

    val live = LiveEngine.run(
      history = series,
      feed = SimulatedMarketFeed.fromSeries(series, ticksPerBar = 2),
      strategy = SmaCross(5, 20, 50),
      risk = RiskMonitor(50_000.0, maxDrawdownPct = 0.99, maxDailyLossPct = 0.99)
    )
    assert(live.tickCount > 0)
    assert(live.equityCurve.nonEmpty)

    assertEquals(CrquantVersion.version, "0.1.0")
