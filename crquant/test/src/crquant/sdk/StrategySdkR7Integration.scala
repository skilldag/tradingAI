package crquant.sdk

import crquant.data.{AShareCostConfig, SampleData}
import crquant.live.RiskMonitor
import java.time.Instant
import munit.FunSuite

class StrategySdkR7Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("PortfolioLiveLoop runs with tick replay"):
    val dailyA = SampleData.dailyBars("A", day, days = 5, seed = 1L)
    val dailyB = SampleData.dailyBars("B", day, days = 5, seed = 2L)
    val feeds  = Map("A" -> dailyA, "B" -> dailyB)
    var ticks  = 0
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        ticks += 1

    val ctx = PortfolioStrategyContext(runMode = RunMode.Live)
    ctx.config.tickImmediate = true
    val result = PortfolioLiveLoop.run(
      lifecycle,
      ctx,
      feeds,
      None,
      topK = 2,
      cost = AShareCostConfig.Default.copy(commissionRate = 0, slippageBps = 0),
      risk = RiskMonitor(100_000.0, maxDrawdownPct = 0.99, maxDailyLossPct = 0.99),
      ticksPerBar = 2,
    )
    assert(result.tickCount > 0)
    assertEquals(ticks, result.tickCount)
    assert(result.equityCurve.nonEmpty)
    assertEquals(ctx.runMode, RunMode.Live)

  test("tickImmediate fills in live loop"):
    val daily = SampleData.dailyBars("TEST", day, days = 3, seed = 1L)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        if tick.symbol == "TEST" && ticksSeen == 0 then
          M.trade.order(ctx, "TEST", 100)
        ticksSeen += 1
      private var ticksSeen = 0

    val ctx = PortfolioStrategyContext(runMode = RunMode.Live)
    ctx.config.tickImmediate = true
    PortfolioLiveLoop.run(
      lifecycle,
      ctx,
      Map("TEST" -> daily, "DUMMY" -> SampleData.dailyBars("DUMMY", day, 3, seed = 2L)),
      None,
      topK = 1,
      cost = AShareCostConfig.Default.copy(commissionRate = 0, slippageBps = 0),
      ticksPerBar = 2,
    )
    assert(M.position(ctx, "TEST").exists(_.qty >= 100))

  test("PortfolioLiveResult halt fields default false"):
    val daily = SampleData.dailyBars("A", day, days = 2, seed = 1L)
    val feeds = Map("A" -> daily, "B" -> SampleData.dailyBars("B", day, 2, seed = 2L))
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
    val result = PortfolioLiveLoop.run(
      lifecycle,
      PortfolioStrategyContext(runMode = RunMode.Live),
      feeds,
      None,
      topK = 1,
      cost = AShareCostConfig.Default.copy(commissionRate = 0, slippageBps = 0),
      ticksPerBar = 2,
    )
    assert(!result.halted)
    assert(result.haltReason.isEmpty)

  test("SimulatedPortfolioFeed merges symbols by time"):
    val a = SampleData.dailyBars("A", day, days = 2, seed = 1L)
    val b = SampleData.dailyBars("B", day, days = 2, seed = 2L)
    val ticks = SimulatedPortfolioFeed.ticks(Map("A" -> a, "B" -> b), Map.empty, ticksPerBar = 1)
    assert(ticks.length >= 4)
    assert(ticks.map(_.time.toEpochMilli).sliding(2).forall {
      case Vector(x, y) => x <= y
      case _            => true
    })
