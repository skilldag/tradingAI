package examples

import crquant.backtest.Cerebro
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import crquant.dsl.{Event, StrategyDsl, def_strategy}
import java.time.Instant

object DslDemo:
  def main(args: Array[String]): Unit =
    val data = SampleData.dailyBars("AAPL", Instant.parse("2020-01-02T00:00:00Z"), 252)

    val macroStrategy = def_strategy.smaCross("SmaCross", fast = 5, slow = 20, size = 100)
    val blockStrategy = StrategyDsl.build { b =>
      b.intParam("fast", 5)
      b.intParam("slow", 20)
      b.intParam("size", 100)
    }
    val handStrategy = SmaCross(5, 20, 100)

    val rMacro = Cerebro.run(data, macroStrategy, commissionRate = 0.001)
    val rBlock = Cerebro.run(data, blockStrategy, commissionRate = 0.001)
    val rHand  = Cerebro.run(data, handStrategy, commissionRate = 0.001)

    println("=== crquant Phase 5: DslDemo ===")
    println(f"macro == hand equity: ${curvesEqual(rMacro.equityCurve, rHand.equityCurve)}")
    println(f"block == hand equity: ${curvesEqual(rBlock.equityCurve, rHand.equityCurve)}")
    println(f"macro trades: ${rMacro.stats.tradeCount} sharpe: ${rMacro.stats.sharpeRatio}%.4f")
    println(f"hand  trades: ${rHand.stats.tradeCount} sharpe: ${rHand.stats.sharpeRatio}%.4f")

  private def curvesEqual(a: Vector[Double], b: Vector[Double], eps: Double = 1e-9): Boolean =
    a.length == b.length && a.lazyZip(b).forall { (x, y) =>
      math.abs(x - y) <= eps
    }
