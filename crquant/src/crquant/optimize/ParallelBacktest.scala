package crquant.optimize

import crquant.backtest.{BacktestResult, Cerebro, Strategy}
import crquant.data.TimeSeries

import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.DurationInt

object ParallelBacktest:

  private given ExecutionContext = ExecutionContext.global

  def run(
      feeds: Map[String, TimeSeries],
      mkStrategy: TimeSeries => Strategy,
      initialCash: Double = 100_000.0,
      commissionRate: Double = 0.001,
      parallelism: Int = Runtime.getRuntime.availableProcessors()
  ): Map[String, BacktestResult] =
    if feeds.isEmpty then Map.empty
    else
      val batches = feeds.toSeq.grouped(math.max(1, parallelism)).toSeq
      val futures = batches.map { batch =>
        Future(batch.map { case (sym, data) =>
          sym -> Cerebro.run(data, mkStrategy(data), initialCash, commissionRate)
        }.toMap)
      }
      val combined = Future.sequence(futures).map(_.foldLeft(Map.empty[String, BacktestResult])(_ ++ _))
      Await.result(combined, 10.minutes)
