package crquant.sdk

import crquant.data.{AShareCostConfig, Bar, SampleData, TimeSeries}
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import munit.FunSuite

class StrategySdkTradeW2Integration extends FunSuite:

  private val start = Instant.parse("2024-06-01T00:00:00Z")

  test("schedule setCommission volumeLimit autoCancel and sellClose"):
    val scheduled = new AtomicInteger(0)
    val dailyA    = SampleData.dailyBars("AAA", start, days = 5, seed = 1L)
    val dailyB    = SampleData.dailyBars("BBB", start, days = 5, seed = 2L)
    val lowBase   = SampleData.dailyBars("LOW", start, days = 5, seed = 3L)
    val lowVol    = TimeSeries("LOW", lowBase.bars.map(_.copy(volume = 400)))
    val halted    = TimeSeries("HALT", Vector(Bar(start, 10, 10, 10, 10, volume = 0)))
    val feeds     = Map("AAA" -> dailyA, "BBB" -> dailyB, "LOW" -> lowVol, "HALT" -> halted)

    val lifecycle = new StrategyLifecycle:
      override def initialize(ctx: StrategyContext): Unit =
        T.setCommission(ctx, buyCost = 0.001, sellCost = 0.002, minCost = 1.0)
        ctx.config.volumeLimit = 0.5
        ctx.config.orderPriceFieldSell = BarField.Close
        T.scheduleFunction(ctx, T.DateRules.everyNDays(2)) { (_, _) =>
          scheduled.incrementAndGet()
        }
      def handleBar(ctx: StrategyContext, data: BarData): Unit =
        val idx = D.tradingDayIndex(ctx)
        if idx == 0 then
          M.trade.order(ctx, "LOW", qty = 500)
          M.trade.order(ctx, "HALT", qty = 100)
          M.trade.order(ctx, "AAA", qty = 100)
        if idx == 1 then
          M.trade.order(ctx, "AAA", qty = -100)

    val ctx = PortfolioStrategyContext()
    ctx.setDataRoot(java.nio.file.Files.createTempDirectory("crquant-trade-w2"), "w2")

    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      feeds,
      universeOn = None,
      topK = 2,
      cost = AShareCostConfig.Default,
    )

    assert(scheduled.get() >= 2)
    assert(M.trade.orders(ctx).exists(o => o.symbol == "HALT" && o.status == OrderStatus.Cancelled))
    val lowTrade = M.trade.trades(ctx).find(_.symbol == "LOW")
    assert(lowTrade.exists(_.qty <= 200))
    val sellTrade = M.trade.trades(ctx).find(t => t.symbol == "AAA" && t.side == OrderSide.Sell)
    sellTrade.foreach { t =>
      val bar = dailyA.bars(2)
      assertEqualsDouble(t.price, bar.close, 0.05)
    }

    val json = SdkRegistry.apiDocJson
    assert(json.contains("setCommission"))
    assert(json.contains("scheduleFunction"))
    assert(json.contains("volumeLimit"))
