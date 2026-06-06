package crquant.sdk

import crquant.data.{AShareCostConfig, SampleData}
import java.time.Instant
import munit.FunSuite

class StrategySdkR6Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("tickImmediate fills order in handleTick"):
    val daily  = SampleData.dailyBars("TEST", day, days = 2, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 3, seed = 2L)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        if tick.time == minute.bars(1).time then
          M.trade.order(ctx, "TEST", 100)

    val ctx = PortfolioStrategyContext()
    ctx.config.tickImmediate = true
    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      Map("TEST" -> daily),
      None,
      topK = 1,
      cost = AShareCostConfig.Default.copy(slippageBps = 0, commissionRate = 0),
      minuteFeeds = Map("TEST" -> minute),
    )
    assert(M.trade.trades(ctx).nonEmpty)
    assert(M.position(ctx, "TEST").exists(_.qty >= 100))

  test("tickImmediate off keeps order pending until next open"):
    val daily  = SampleData.dailyBars("TEST", day, days = 3, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 2, seed = 2L)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        M.trade.order(ctx, "TEST", 100)

    val ctx = PortfolioStrategyContext()
    ctx.config.tickImmediate = false
    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      Map("TEST" -> daily),
      None,
      topK = 1,
      cost = AShareCostConfig.Default.copy(slippageBps = 0, commissionRate = 0),
      minuteFeeds = Map("TEST" -> minute),
    )
    assert(M.trade.trades(ctx).nonEmpty)
    assert(M.trade.trades(ctx).head.time.toEpochMilli >= daily.bars(1).time.toEpochMilli)

  test("rebalance still executes at next open not tick"):
    val daily  = SampleData.dailyBars("TEST", day, days = 2, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 2, seed = 2L)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        M.trade.rebalanceEqualWeight(ctx, Seq("TEST"))

    val ctx = PortfolioStrategyContext()
    ctx.config.tickImmediate = true
    val result = PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      Map("TEST" -> daily),
      None,
      topK = 1,
      cost = AShareCostConfig.Default.copy(slippageBps = 0, commissionRate = 0),
      minuteFeeds = Map("TEST" -> minute),
    )
    assert(result.trades.nonEmpty)
    assert(result.trades.head.time == daily.bars(1).time)
