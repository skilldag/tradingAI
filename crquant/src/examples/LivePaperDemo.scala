package examples

import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import crquant.live.*
import java.time.Instant

object LivePaperDemo:
  def main(args: Array[String]): Unit =
    val history = SampleData.dailyBars("AAPL", Instant.parse("2023-01-01T00:00:00Z"), 60)
    val feed    = SimulatedMarketFeed.fromSeries(history, ticksPerBar = 4)
    val risk    = RiskMonitor(100_000.0, maxDrawdownPct = 0.25, maxDailyLossPct = 0.10)

    val res = LiveEngine.run(
      history = history,
      feed = feed,
      strategy = SmaCross(5, 20, 100),
      initialCash = 100_000.0,
      commissionRate = 0.001,
      risk = risk
    )

    println("=== crquant Phase 6: LivePaperDemo ===")
    println(f"ticks processed: ${res.tickCount}")
    println(f"trades:          ${res.stats.tradeCount}")
    println(f"total return:    ${res.stats.totalReturn * 100}%.2f%%")
    println(f"sharpe:          ${res.stats.sharpeRatio}%.4f")
    println(f"halted:          ${res.halted}")
    res.haltReason.foreach(r => println(f"halt reason:     $r"))
