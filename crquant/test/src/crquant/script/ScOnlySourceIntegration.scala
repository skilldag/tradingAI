package crquant.script

import munit.FunSuite
import java.nio.file.Files

class ScOnlySourceIntegration extends FunSuite:

  test("read returns builtin .sc when no user copy"):
    val root = Files.createTempDirectory("sc-only")
    val src  = StrategySourceStore.read(root, "momentum_top10")
    assertEquals(src.map(_.contains("StrategyLifecycle")), Right(true))
    assertEquals(src.map(_.contains("M.rank")), Right(true))

  test("read prefers user .sc over builtin"):
    val root     = Files.createTempDirectory("sc-user")
    val dataRoot = root.resolve("data/strategies")
    Files.createDirectories(dataRoot)
    val marker = "USER_SC_MARKER_12345"
    Files.writeString(
      dataRoot.resolve("momentum_top10.sc"),
      s"""import crquant.sdk._
         |
         |object Strategy extends StrategyLifecycle:
         |  override def initialize(ctx: StrategyContext): Unit = ()
         |  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
         |    ctx.log.info("$marker")
         |""".stripMargin,
    )
    val src = StrategySourceStore.read(root, "momentum_top10")
    assertEquals(src.map(_.contains(marker)), Right(true))
