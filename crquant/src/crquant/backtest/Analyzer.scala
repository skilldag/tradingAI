package crquant.backtest

import breeze.linalg.DenseVector
import crquant.metrics.QuantMetrics

final case class PerformanceStats(
    totalReturn: Double,
    annualizedReturn: Double,
    sharpeRatio: Double,
    maxDrawdown: Double,
    tradeCount: Int
)

object Analyzer:

  def fromEquity(
      equity: scala.collection.immutable.Vector[Double],
      trades: scala.collection.immutable.Vector[Trade]
  ): PerformanceStats =
    if equity.length < 2 then
      PerformanceStats(0.0, 0.0, 0.0, 0.0, trades.length)
    else
      val start = equity.head
      val end   = equity.last
      val total = if start == 0.0 then 0.0 else (end - start) / start
      val rets = QuantMetrics.logReturns(DenseVector(equity.toArray))
      PerformanceStats(
        totalReturn = total,
        annualizedReturn = QuantMetrics.annualizedReturn(rets),
        sharpeRatio = QuantMetrics.sharpeRatio(rets),
        maxDrawdown = QuantMetrics.maxDrawdown(DenseVector(equity.toArray)),
        tradeCount = trades.length
      )
