package crquant.optimize

import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import java.time.Instant
import munit.FunSuite

class Phase4ParallelSpec extends FunSuite:

  test("parallel backtest and grid search rank by sharpe"):
    val start = Instant.parse("2024-01-01T00:00:00Z")
    val feeds = Seq("A", "B", "C").map { s =>
      s -> SampleData.dailyBars(s, start, 80, seed = s.hashCode.toLong)
    }.toMap

    val results = ParallelBacktest.run(
      feeds,
      SmaCross.forData(50),
      initialCash = 20_000.0,
      commissionRate = 0.0,
      parallelism = 2
    )
    assertEquals(results.size, 3)
    assert(results.values.forall(_.equityCurve.nonEmpty))

    val data  = feeds("A")
    val grid  = ParamGrid(Seq(3, 5), Seq(10, 15))
    val ranked = ParameterOptimizer.gridSearch(
      data,
      grid,
      SmaCross.factory(50),
      initialCash = 20_000.0,
      commissionRate = 0.0,
      parallelism = 2
    )
    assertEquals(ranked.size, grid.size)
    assert(ranked.head.score >= ranked.last.score)
    assert(ranked.forall(r => r.fastPeriod < r.slowPeriod))
