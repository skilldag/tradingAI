package crquant.optimize

import crquant.backtest.{BacktestResult, Cerebro, PerformanceStats, Strategy}
import crquant.data.TimeSeries

import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.DurationInt

object ParameterOptimizer:

  private given ExecutionContext = ExecutionContext.global

  final case class RankedResult(
      fastPeriod: Int,
      slowPeriod: Int,
      result: BacktestResult,
      score: Double
  )

  def gridSearch(
      data: TimeSeries,
      grid: ParamGrid,
      mkStrategy: (Int, Int) => Strategy,
      initialCash: Double = 100_000.0,
      commissionRate: Double = 0.001,
      scoreFn: PerformanceStats => Double = _.sharpeRatio,
      parallelism: Int = Runtime.getRuntime.availableProcessors()
  ): Vector[RankedResult] =
    val combos = grid.combinations
    if combos.isEmpty then Vector.empty
    else
      val batches = combos.grouped(math.max(1, parallelism)).toSeq
      val futures = batches.map { batch =>
        Future {
          batch.map { case (f, s) =>
            val res = Cerebro.run(data, mkStrategy(f, s), initialCash, commissionRate)
            RankedResult(f, s, res, scoreFn(res.stats))
          }
        }
      }
      val all = Await.result(Future.sequence(futures), 10.minutes).flatten
      all.sortBy(-_.score).toVector

  def best(
      data: TimeSeries,
      grid: ParamGrid,
      mkStrategy: (Int, Int) => Strategy,
      initialCash: Double = 100_000.0,
      commissionRate: Double = 0.001,
      scoreFn: PerformanceStats => Double = _.sharpeRatio
  ): Option[RankedResult] =
    gridSearch(data, grid, mkStrategy, initialCash, commissionRate, scoreFn).headOption
