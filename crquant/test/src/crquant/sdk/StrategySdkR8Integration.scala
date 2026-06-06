package crquant.sdk

import crquant.data.{AShareCostConfig, SampleData}
import crquant.script.StrategySourceStore
import java.time.Instant
import munit.FunSuite

class StrategySdkR8Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("D.tradingDay delegates to runtime"):
    val ctx = PortfolioStrategyContext()
    val dailyA = SampleData.dailyBars("A", day, days = 5, seed = 1L)
    val dailyB = SampleData.dailyBars("B", day, days = 5, seed = 2L)
    val feeds = Map("A" -> dailyA, "B" -> dailyB)
    val lifecycle = new StrategyLifecycle:
      def handleBar(c: StrategyContext, data: BarData): Unit = ()
    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      feeds,
      None,
      topK = 2,
      cost = AShareCostConfig.Default,
    )
    assert(D.tradingDay(ctx).getYear >= 2020)

  test("M.trade.orderValue registers order"):
    val daily = SampleData.dailyBars("000001", day, days = 3, seed = 1L)
    val feeds =
      Map("000001" -> daily, "000002" -> SampleData.dailyBars("000002", day, 3, seed = 2L))
    val ctx = PortfolioStrategyContext()
    val lifecycle = new StrategyLifecycle:
      def handleBar(c: StrategyContext, data: BarData): Unit =
        M.trade.orderValue(c, "000001", 5000.0)
    PortfolioBacktestLoop.run(
      lifecycle,
      ctx,
      feeds,
      None,
      topK = 2,
      cost = AShareCostConfig.Default.copy(commissionRate = 0, slippageBps = 0),
    )
    assert(M.trade.openOrders(ctx).nonEmpty || M.trade.orders(ctx).nonEmpty)

  test("momentum_top10.sc validates with D/M API"):
    val src = StrategySourceStore.builtinSc("momentum_top10").get
    assert(src.contains("D.isRebalanceDay"))
    assert(src.contains("M.rank"))
    assert(src.contains("M.trade.rebalanceEqualWeight"))
    assert(ScalaScriptSession.validate(src).isRight)

  test("SdkRegistry documents M/D/T namespaces"):
    val json = SdkRegistry.apiDocJson
    assert(json.contains(""""namespaces":["D","M","T"]"""))
    assert(!json.contains("ctx.trade"))
    assert(json.contains("bigquantMap"))
