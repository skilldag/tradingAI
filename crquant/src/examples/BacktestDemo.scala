package examples

import crquant.backtest.*
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import java.time.Instant

object BacktestDemo:
  def main(args: Array[String]): Unit =
    val data = SampleData.dailyBars("AAPL", Instant.parse("2020-01-02T00:00:00Z"), 504)
    val res  = Cerebro.run(data, SmaCross(fastPeriod = 5, slowPeriod = 20, size = 100))

    println("=== crquant Phase 3: BacktestDemo (SMA Cross) ===")
    println(f"symbol:     ${data.symbol}")
    println(f"bars:       ${data.length}")
    println(f"trades:     ${res.stats.tradeCount}")
    println(f"total ret:  ${res.stats.totalReturn * 100}%.2f%%")
    println(f"ann. ret:   ${res.stats.annualizedReturn * 100}%.2f%%")
    println(f"sharpe:     ${res.stats.sharpeRatio}%.4f")
    println(f"max dd:     ${res.stats.maxDrawdown * 100}%.2f%%")
    println(f"final eq:   ${res.equityCurve.last}%.2f")
