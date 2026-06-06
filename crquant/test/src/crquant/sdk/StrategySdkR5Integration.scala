package crquant.sdk

import crquant.data.{Bar, SampleData, TimeSeries}
import crquant.selection.{PortfolioBacktestResult, PortfolioBroker, RebalanceSchedule}
import crquant.data.AShareCostConfig
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import munit.FunSuite

class StrategySdkR5Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("MinuteTickReplay sorts ticks by time"):
    val minute = SampleData.minuteBars("A", day, minutes = 10, seed = 1L)
    val ticks  = MinuteTickReplay.ticksOnDay(day, Map("A" -> minute))
    assertEquals(ticks.length, 10)
    assert(ticks.map(_.time.toEpochMilli).sliding(2).forall { case Vector(a, b) => a <= b })

  test("handleTick invoked when minute feeds present"):
    val daily  = SampleData.dailyBars("TEST", day, days = 3, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 5, seed = 2L)
    val counter = AtomicInteger(0)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        counter.incrementAndGet()
        assertEquals(tick.symbol, "TEST")
        assert(tick.price > 0)

    val ctx = PortfolioStrategyContext()
    val result = PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      Map("TEST" -> daily),
      None,
      topK = 1,
      cost = AShareCostConfig.Default,
      minuteFeeds = Map("TEST" -> minute),
    )
    assert(result.isInstanceOf[PortfolioBacktestResult])
    assertEquals(counter.get(), 5)

  test("BarData currentTime follows tick"):
    val daily  = SampleData.dailyBars("TEST", day, days = 2, seed = 1L)
    val minute = SampleData.minuteBars("TEST", day, minutes = 3, seed = 2L)
    val barData = new PortfolioBarData(Map("TEST" -> daily), Map("TEST" -> minute), None)
    barData.setDay(day)
    val tickT = minute.bars(1).time
    barData.setTickTime(tickT)
    assertEquals(barData.currentTime, tickT)
    assertEquals(barData.current("TEST", BarField.Close), Some(minute.bars(1).close))

  test("no handleTick without minute feeds"):
    val daily = SampleData.dailyBars("TEST", day, days = 2, seed = 1L)
    val counter = AtomicInteger(0)
    val lifecycle = new StrategyLifecycle:
      def handleBar(ctx: StrategyContext, data: BarData): Unit = ()
      override def handleTick(ctx: StrategyContext, tick: SdkTick): Unit =
        counter.incrementAndGet()
    PortfolioBacktestLoop.run(
      lifecycle,
      ctx = PortfolioStrategyContext(),
      feeds = Map("TEST" -> daily),
      universeOn = None,
      topK = 1,
      cost = AShareCostConfig.Default,
      minuteFeeds = Map.empty,
    )
    assertEquals(counter.get(), 0)
