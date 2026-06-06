package crquant.sdk

import crquant.data.{AShareCostConfig, Bar}
import crquant.selection.{PortfolioBroker, RebalanceSchedule}
import java.time.Instant
import munit.FunSuite

class StrategySdkR3Integration extends FunSuite:

  private val days = Vector(
    Instant.parse("2020-01-02T00:00:00Z"),
    Instant.parse("2020-01-03T00:00:00Z"),
    Instant.parse("2020-01-06T00:00:00Z"),
    Instant.parse("2020-01-07T00:00:00Z"),
    Instant.parse("2020-01-08T00:00:00Z"),
  )

  test("rebalance every_n_days:3"):
    val reb = RebalanceSchedule.rebalanceDays("every_n_days:3", days)
    assertEquals(reb.size, 2)
    assert(reb.contains(days.head))
    assert(reb.contains(days(3)))

  test("rebalance weekly_first"):
    val reb = RebalanceSchedule.rebalanceDays("weekly_first", days)
    assert(reb.contains(days.head))
    assert(reb.contains(days(2)))

  test("orderValue buys by dollar amount"):
    val broker = PortfolioBroker(100_000.0, AShareCostConfig.Default)
    val bar    = Bar(days(1), 10, 10, 10, 10, 1000)
    val fills  = broker.executeOrderValue("000001", 10_000.0, bar)
    assert(fills.nonEmpty)
    assert(broker.positions.get("000001").exists(_ >= 1000))

  test("orderPercent is incremental vs orderTargetPercent"):
    val bar = Bar(days(1), 10, 10, 10, 10, 1000)
    val broker = PortfolioBroker(100_000.0, AShareCostConfig.Default)
    broker.executeTargetQty("000001", 500, bar)
    broker.executeOrderPercent("000001", 0.1, bar, 100_000.0)
    val qtyIncremental = broker.positions.getOrElse("000001", 0)
    val broker2 = PortfolioBroker(100_000.0, AShareCostConfig.Default)
    broker2.executeTargetPercent("000001", 0.1, bar, 100_000.0)
    val qtyTarget = broker2.positions.getOrElse("000001", 0)
    assert(qtyIncremental > qtyTarget)

  test("cancelOrder removes pending"):
    val ctx = PortfolioStrategyContext()
    ctx.bindRuntime(days, Set.empty, (_, _) => RankResult(Vector.empty), (_, _) => RankResult(Vector.empty), Set("000001"), PortfolioBroker(1e5, AShareCostConfig.Default))
    ctx.initTradeGateway(_ => ())
    val id = M.trade.orderValue(ctx, "000001", 5000.0)
    assert(M.trade.openOrders(ctx).nonEmpty)
    assert(M.trade.cancelOrder(ctx, id))
    assert(M.trade.order(ctx, id).exists(_.status == OrderStatus.Cancelled))
    assert(M.trade.openOrders(ctx).isEmpty)

  test("orders.order lookup"):
    val ctx = PortfolioStrategyContext()
    ctx.bindRuntime(Vector.empty, Set.empty, (_, _) => RankResult(Vector.empty), (_, _) => RankResult(Vector.empty), Set("000001"), PortfolioBroker(1e5, AShareCostConfig.Default))
    ctx.initTradeGateway(_ => ())
    val id = M.trade.orderTargetPercent(ctx, "000001", 0.2)
    assert(M.trade.order(ctx, id).exists(_.symbol == "000001"))

  test("params.rebalance drives isRebalanceDay"):
    val ctx = PortfolioStrategyContext()
    ctx.params.rebalance = "every_n_days:2"
    val reb = RebalanceSchedule.rebalanceDays(ctx.params.rebalance, days)
    ctx.bindRuntime(days, reb, (_, _) => RankResult(Vector.empty), (_, _) => RankResult(Vector.empty), Set.empty, PortfolioBroker(1e5, AShareCostConfig.Default))
    ctx.setDay(days(2))
    assert(D.isRebalanceDay(ctx))

  test("WeightTable loads CSV and normalizes weights"):
    val root = java.nio.file.Files.createTempDirectory("sdk-r3-wt")
    val csv  = root.resolve("weights.csv")
    java.nio.file.Files.writeString(
      csv,
      "date,symbol,weight\n2020-01-02,000001,2\n2020-01-02,000002,2\n",
    )
    WeightTable.load(csv) match
      case Right(wt) =>
        val m = wt.weightsOn(java.time.LocalDate.parse("2020-01-02")).get
        assertEquals(m("000001"), 0.5, 1e-9)
        assertEquals(m("000002"), 0.5, 1e-9)
      case Left(err) => fail(err)

  test("rebalanceToWeights allocates by weight"):
    val cost   = AShareCostConfig.Default.copy(slippageBps = 0, commissionRate = 0)
    val broker = PortfolioBroker(100_000.0, cost)
    val bar    = Bar(days(1), 10, 10, 10, 10, 1000)
    broker.executeRebalanceToWeights(Map("000001" -> 0.6, "000002" -> 0.4), Map("000001" -> bar, "000002" -> bar))
    assert(broker.positions.get("000001").exists(_ > 0))
    assert(broker.positions.get("000002").exists(_ > 0))

  test("avgCost reflects buy price"):
    val broker = PortfolioBroker(100_000.0, AShareCostConfig.Default.copy(slippageBps = 0))
    val bar    = Bar(days(1), 10, 10, 10, 10, 1000)
    broker.executeMarketQty("000001", 1000, bar)
    assertEquals(broker.avgCost("000001"), 10.0, 1e-6)

  test("rankExpr rejects unregistered expr"):
    val ctx = PortfolioStrategyContext()
    ctx.bindRuntime(days, Set.empty, (_, _) => RankResult(Vector.empty), (_, _) => RankResult(Vector.empty), Set("000001"), PortfolioBroker(1e5, AShareCostConfig.Default))
    ctx.setDay(days(1))
    assert(M.rankExpr(ctx, "unknown_factor", 20).top(10).isEmpty)

  test("loadWeights wires M.weightsOn"):
    val root = java.nio.file.Files.createTempDirectory("sdk-r3-load")
    val data = root.resolve("data")
    java.nio.file.Files.createDirectories(data)
    java.nio.file.Files.writeString(
      data.resolve("my_weights.csv"),
      "date,symbol,weight\n2020-01-06,000001,1.0\n",
    )
    val ctx = PortfolioStrategyContext()
    ctx.setDataRoot(data, "test")
    M.loadWeights(ctx, "my_weights.csv") match
      case Right(_) =>
        assert(M.weightsOn(ctx, java.time.LocalDate.parse("2020-01-06")).exists(_.contains("000001")))
      case Left(err) => fail(err)

  test("ctx.log writes sdk.log"):
    val root = java.nio.file.Files.createTempDirectory("sdk-r3-log")
    val data = root.resolve("data")
    val ctx  = PortfolioStrategyContext()
    ctx.setDataRoot(data, "my-strategy")
    ctx.log("hello r3")
    val logPath = data.resolve("strategies/sdk.log")
    assert(java.nio.file.Files.exists(logPath))
    assert(java.nio.file.Files.readString(logPath).contains("my-strategy"))
    assert(java.nio.file.Files.readString(logPath).contains("hello r3"))

  test("config.effectiveCost uses slippageBps"):
    val cfg = RunConfig(slippageBps = 25)
    assertEquals(cfg.effectiveCost.slippageBps, 25)
