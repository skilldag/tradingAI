package crquant.metrics

import breeze.linalg.*
import munit.FunSuite

class QuantMetricsSpec extends FunSuite:
  test("logReturns length and maxDrawdown on known series"):
    val prices = DenseVector(100.0, 110.0, 99.0, 105.0)
    val rets   = QuantMetrics.logReturns(prices)
    assertEquals(rets.length, 3)
    assert(QuantMetrics.maxDrawdown(prices) > 0.0)
