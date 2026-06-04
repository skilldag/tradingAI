package crquant.backtest

import crquant.backtest.strategies.SmaCross
import crquant.data.{Bar, TimeSeries}
import java.time.Instant
import munit.FunSuite

/** Phase 3 集成测试：撮合时序 + 双均线回测 */
class Phase3BacktestSpec extends FunSuite:

  test("next bar open fill and sma cross backtest"):
    val t0 = Instant.parse("2024-01-01T00:00:00Z")
    val bars = Vector(
      Bar(t0, 10, 10, 10, 10, 1000),
      Bar(t0.plusSeconds(86400), 10, 10, 10, 10, 1000),
      Bar(t0.plusSeconds(86400 * 2), 10, 10, 10, 10, 1000)
    )
    val data = TimeSeries("T", bars)

    val broker = Broker(10_000.0, 0.0)
    broker.buy(10)
    broker.fillAtOpen(bars(1))
    assertEquals(broker.position, 10)
    assertEqualsDouble(broker.cash, 9900.0, 1e-6)

    val uptrend = TimeSeries(
      "UP",
      (0 until 40).map { i =>
        val p = 100.0 + i * 2.0
        Bar(t0.plusSeconds(86400L * i), p, p, p, p, 1000)
      }.toVector
    )
    val res = Cerebro.run(uptrend, SmaCross(3, 8, 50), initialCash = 50_000.0, commissionRate = 0.0)
    assert(res.stats.tradeCount >= 1)
    assert(res.equityCurve.last > res.equityCurve.head)
    assert(res.stats.totalReturn > 0.0)
