package examples

import crquant.backtest.Cerebro
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import crquant.optimize.{ParamGrid, ParameterOptimizer, Timing}
import java.time.Instant

object BenchmarkDemo:
  def main(args: Array[String]): Unit =
    val start = Instant.parse("2020-01-02T00:00:00Z")
    val data  = SampleData.dailyBars("BENCH", start, 504)

    val (_, backtestMs) = Timing.timed("single backtest") {
      Cerebro.run(data, SmaCross(5, 20, 100))
    }

    val grid = ParamGrid(Seq(3, 5, 8, 10), Seq(15, 20, 30, 40))
    val (_, gridMs) = Timing.timed(s"grid ${grid.size} combos") {
      ParameterOptimizer.gridSearch(data, grid, SmaCross.factory(100), parallelism = 4)
    }

    println("=== crquant Phase 7: BenchmarkDemo ===")
    println(f"version:      ${crquant.CrquantVersion.version}")
    println(f"bars:         ${data.length}")
    println(f"backtest ms:  $backtestMs")
    println(f"grid ms:      $gridMs (${grid.size} combos)")
    println(Timing.gcSummary)
