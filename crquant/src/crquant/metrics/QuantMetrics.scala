package crquant.metrics

import breeze.linalg.*
import breeze.numerics.log
import breeze.stats.mean

/** 日频收益与风险指标（Phase 0） */
object QuantMetrics:
  val TradingDays: Int = 252

  def logReturns(prices: DenseVector[Double]): DenseVector[Double] =
    val n = prices.length
    if n < 2 then DenseVector[Double]()
    else
      val r = DenseVector.zeros[Double](n - 1)
      var i = 0
      while i < n - 1 do
        r(i) = log(prices(i + 1) / prices(i))
        i += 1
      r

  /** 线性年化：日均对数收益 × 252 */
  def annualizedReturn(dailyReturns: DenseVector[Double]): Double =
    if dailyReturns.length == 0 then 0.0
    else mean(dailyReturns) * TradingDays

  def sharpeRatio(
      dailyReturns: DenseVector[Double],
      riskFreeDaily: Double = 0.0
  ): Double =
    val n = dailyReturns.length
    if n < 2 then 0.0
    else
      val excess = dailyReturns - riskFreeDaily
      val mu     = mean(excess)
      var variance = 0.0
      var i        = 0
      while i < n do
        val d = excess(i) - mu
        variance += d * d
        i += 1
      val std = math.sqrt(variance / (n - 1))
      if std == 0.0 then 0.0
      else (mu / std) * math.sqrt(TradingDays)

  def maxDrawdown(prices: DenseVector[Double]): Double =
    if prices.length < 2 then 0.0
    else
      var peak  = prices(0)
      var maxDd = 0.0
      var i     = 0
      while i < prices.length do
        val price = prices(i)
        peak = math.max(peak, price)
        val dd = (peak - price) / peak
        maxDd = math.max(maxDd, dd)
        i += 1
      maxDd
