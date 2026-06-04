package examples

import breeze.linalg.*
import crquant.metrics.QuantMetrics
import scala.util.Random

/** Phase 0：随机价格 → 年化收益、夏普、最大回撤 */
object HelloQuant:
  private val NBars = 500
  private val Seed  = 42L

  def randomPrices(n: Int, seed: Long): DenseVector[Double] =
    val rng   = new Random(seed)
    val s0    = 100.0
    val mu    = 0.0002
    val sigma = 0.015
    val p     = DenseVector.zeros[Double](n)
    p(0) = s0
    var i = 1
    while i < n do
      val z = rng.nextGaussian()
      p(i) = p(i - 1) * math.exp(mu - 0.5 * sigma * sigma + sigma * z)
      i += 1
    p

  def main(args: Array[String]): Unit =
    val prices  = randomPrices(NBars, Seed)
    val returns = QuantMetrics.logReturns(prices)

    val annRet = QuantMetrics.annualizedReturn(returns)
    val sharpe = QuantMetrics.sharpeRatio(returns)
    val maxDd  = QuantMetrics.maxDrawdown(prices)

    println("=== crquant Phase 0 (Scala 3 + Mill) ===")
    println(f"bars:              $NBars")
    println(f"seed:              $Seed")
    println(f"final price:       ${prices(prices.length - 1)}%.4f")
    println(f"annualized return: ${annRet * 100}%.4f%%")
    println(f"sharpe ratio:      $sharpe%.4f")
    println(f"max drawdown:      ${maxDd * 100}%.4f%%")
