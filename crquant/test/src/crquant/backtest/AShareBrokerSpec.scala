package crquant.backtest

import crquant.data.{AShareCostConfig, Bar}
import java.time.Instant
import munit.FunSuite

class AShareBrokerSpec extends FunSuite:

  test("t1 block same day sell and stamp tax on sell"):
    val cfg    = AShareCostConfig.Default
    val broker = AShareBroker(100_000, cfg)
    val t0     = Instant.parse("2024-01-02T00:00:00Z")
    val t1     = Instant.parse("2024-01-03T00:00:00Z")
    val b0     = Bar(t0, 10, 10, 10, 10, 1000)
    val b1     = Bar(t1, 10, 10, 10, 10, 1000)

    broker.buy(100)
    broker.fillAtOpen(b0)
    assertEquals(broker.position, 100)

    broker.sell(100)
    broker.fillAtOpen(b0)
    assertEquals(broker.position, 100)

    broker.sell(100)
    broker.fillAtOpen(b1)
    assert(broker.position < 100)

    val sellTrade = broker.trades.find(_.side == Side.Sell).get
    assert(sellTrade.commission > 0)
