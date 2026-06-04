package crquant.live

import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import java.time.Instant
import munit.FunSuite

class Phase6LiveSpec extends FunSuite:

  test("live engine processes ticks and risk monitor halts on drawdown"):
    val t0      = Instant.parse("2024-06-01T00:00:00Z")
    val history = SampleData.dailyBars("L", t0, 30, seed = 1L)
    val feed    = SimulatedMarketFeed.fromSeries(history, ticksPerBar = 2)

    val res = LiveEngine.run(
      history = history,
      feed = feed,
      strategy = SmaCross(3, 8, 10),
      initialCash = 10_000.0,
      commissionRate = 0.0,
      risk = RiskMonitor(10_000.0, maxDrawdownPct = 0.99, maxDailyLossPct = 0.99)
    )
    assert(res.tickCount > 0)
    assert(res.equityCurve.nonEmpty)

    val risk = RiskMonitor(10_000.0, maxDrawdownPct = 0.15, maxDailyLossPct = 0.99)
    risk.check(10_000.0, t0)
    risk.check(8_000.0, t0.plusSeconds(3600))
    assert(risk.halted)
    assert(risk.haltReason.isDefined)
