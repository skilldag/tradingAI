package examples

import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import crquant.optimize.*
import java.time.Instant

object ParallelOptimizeDemo:
  def main(args: Array[String]): Unit =
    val start = Instant.parse("2020-01-02T00:00:00Z")
    val symbols = Seq("AAPL", "MSFT", "GOOG", "AMZN", "META")

    val feeds = symbols.map { sym =>
      sym -> SampleData.dailyBars(sym, start, 252, seed = sym.hashCode.toLong)
    }.toMap

    val mkStrategy = SmaCross.forData(100)
    val (parallelRes, parMs) = Timing.timed("parallel symbols") {
      ParallelBacktest.run(feeds, mkStrategy, parallelism = 4)
    }

    val data   = feeds("AAPL")
    val grid   = ParamGrid(Seq(3, 5, 8, 10), Seq(15, 20, 30))
    val factory = SmaCross.factory(100)
    val (ranked, gridMs) = Timing.timed("grid search") {
      ParameterOptimizer.gridSearch(data, grid, factory, parallelism = 4)
    }

    val best = ranked.headOption

    println("=== crquant Phase 4: ParallelOptimizeDemo ===")
    println(f"symbols:       ${symbols.size}")
    println(f"parallel ms:   $parMs")
    parallelRes.foreach { case (sym, r) =>
      println(f"  $sym%-5s trades=${r.stats.tradeCount}%3d sharpe=${r.stats.sharpeRatio}%.3f")
    }
    println(f"grid combos:   ${grid.size}")
    println(f"grid search ms:$gridMs")
    best.foreach { b =>
      println(f"best AAPL:     fast=${b.fastPeriod} slow=${b.slowPeriod} sharpe=${b.score}%.4f")
    }
    println(Timing.gcSummary)
