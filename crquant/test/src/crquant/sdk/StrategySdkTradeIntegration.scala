package crquant.sdk

import crquant.data.{AShareCostConfig, Bar, SampleData, TimeSeries}
import java.nio.file.Files
import java.time.{Instant, LocalDate, ZoneOffset}
import java.util.concurrent.atomic.AtomicInteger
import munit.FunSuite

class StrategySdkTradeIntegration extends FunSuite:

  private val start   = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  test("prepare options canTrade record and orderLots"):
    val tmp = Files.createTempDirectory("crquant-trade")
    val flagSet = new AtomicInteger(0)

    val dailyA = SampleData.dailyBars("AAA", start, days = 5, seed = 1L)
    val dailyB = SampleData.dailyBars("BBB", start, days = 5, seed = 2L)
    val halted = TimeSeries(
      "HALT",
      Vector(Bar(start, 10, 10, 10, 10, volume = 0)),
    )
    val feeds = Map("AAA" -> dailyA, "BBB" -> dailyB, "HALT" -> halted)

    val lifecycle = new StrategyLifecycle:
      override def prepare(ctx: StrategyContext): Unit =
        T.setOption(ctx, "flag", 42)
        ctx.setInstruments(Seq("AAA", "BBB"))
      override def initialize(ctx: StrategyContext): Unit =
        assertEquals(T.option(ctx, "flag"), Some(42))
        flagSet.incrementAndGet()
      def handleBar(ctx: StrategyContext, data: BarData): Unit =
        assert(D.canTrade(data, "AAA"))
        assert(!D.canTrade(data, "HALT"))
        assertEquals(D.currentDt(data), D.tradingDay(ctx))
        T.record(ctx, "close_aaa", D.current(data, "AAA", BarField.Close).getOrElse(0.0))
        M.trade.orderLots(ctx, "AAA", 1)

    val ctx = PortfolioStrategyContext()
    ctx.setDateRange(startLd, startLd.plusDays(4))
    ctx.setInstruments(feeds.keys.toSeq.sorted)
    ctx.setDataRoot(tmp, "trade_test")

    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      feeds,
      universeOn = None,
      topK = 2,
      cost = AShareCostConfig.Default,
    )

    assertEquals(flagSet.get(), 1)
    val recordFile = tmp.resolve(s"research/records/trade_test/$startLd.jsonl")
    assert(Files.exists(recordFile))
    assert(Files.readString(recordFile).contains("close_aaa"))

    val qtyOrder = M.trade.orders(ctx).find(_.symbol == "AAA")
    assert(qtyOrder.exists(_.qty == 100))

    val json = SdkRegistry.apiDocJson
    assert(json.contains("prepare"))
    assert(json.contains("canTrade") || json.contains("orderLots"))
