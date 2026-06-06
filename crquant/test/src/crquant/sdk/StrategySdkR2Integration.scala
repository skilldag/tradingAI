package crquant.sdk

import crquant.data.{AShareCostConfig, Bar}
import crquant.selection.PortfolioBroker
import java.time.Instant
import munit.FunSuite

class StrategySdkR2Integration extends FunSuite:

  test("userStore file roundtrip"):
    val root = java.nio.file.Files.createTempDirectory("sdk-r2-store")
    val data = root.resolve("data")
    UserStoreFile.save(data, "momentum_top10", Map("counter" -> 3, "tag" -> "test"))
    val loaded = UserStoreFile.load(data, "momentum_top10")
    assertEquals(loaded.get("counter"), Some(3))
    assertEquals(loaded.get("tag"), Some("test"))

  test("orderTargetPercent executes at next open"):
    val broker = PortfolioBroker(100_000.0, AShareCostConfig.Default)
    val t1   = Instant.parse("2020-01-03T00:00:00Z")
    val bar1 = Bar(t1, 10, 10, 10, 10, 1000)
    val fills  = broker.executeTargetPercent("000001", 0.5, bar1, portfolioEquity = 100_000.0)
    assert(fills.nonEmpty, "expected buy fill")
    assert(broker.positions.get("000001").exists(_ > 0))

  test("trade gateway queues and reports orders"):
    val ctx = PortfolioStrategyContext()
    ctx.bindRuntime(Vector.empty, Set.empty, (_, _) => RankResult(Vector.empty), (_, _) => RankResult(Vector.empty), Set("000001"), PortfolioBroker(1e5, AShareCostConfig.Default))
    var seen = 0
    ctx.initTradeGateway(_ => seen += 1)
    val id = M.trade.orderTargetPercent(ctx, "000001", 0.1)
    assert(id > 0)
    assertEquals(seen, 1)
    assert(M.trade.openOrders(ctx).nonEmpty)

  test("script with orderTargetPercent compiles"):
    val src =
      """import crquant.sdk._
        |object Strategy extends StrategyLifecycle:
        |  def handleBar(ctx: StrategyContext, data: BarData): Unit =
        |    M.trade.orderTargetPercent(ctx, "000001", 0.1)
        |""".stripMargin
    assert(ScalaScriptSession.validate(src).isRight)
