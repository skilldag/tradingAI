package crquant.script

import crquant.ui.StrategyBackend
import munit.FunSuite

class StrategyScriptIntegration extends FunSuite:

  private val validScript =
    """def initialize(ctx):
      |    ctx.top_k = 10
      |    ctx.lookback = 20
      |
      |def handle_data(ctx, data):
      |    if not ctx.is_rebalance_day():
      |        return
      |    ranked = ctx.rank("momentum", lookback=ctx.lookback)
      |    ctx.rebalance_equal_weight(ranked.top(ctx.top_k))
      |""".stripMargin

  test("parse and validate momentum script"):
    val (_, v) = CrqValidator.validateSource(validScript)
    assert(v.ok, v.errors.mkString("; "))

  test("reject unknown ctx method"):
    val bad = validScript.replace("is_rebalance_day", "is_foo_day")
    val (_, v) = CrqValidator.validateSource(bad)
    assert(!v.ok)
    assert(v.errors.exists(_.msg.contains("is_foo")))

  test("builtin crq template loads"):
    val src = StrategySourceStore.builtinCrq("momentum_top10")
    assert(src.isDefined)
    val (_, v) = CrqValidator.validateSource(src.get)
    assert(v.ok, v.errors.mkString("; "))

  test("builtin sc template loads"):
    val src = StrategySourceStore.builtinSc("momentum_top10")
    assert(src.isDefined)
    assert(crquant.sdk.ScalaScriptSession.validate(src.get).isRight)

  test("source API json shape for default sc"):
    val root = java.nio.file.Files.createTempDirectory("crq-script")
    val getJson = StrategyBackend.sourceGetJson(root, "momentum_top10")
    assert(getJson.contains(""""ok":true"""))
    assert(getJson.contains("handleBar") || getJson.contains("StrategyLifecycle"))

  test("PUT source validates and stores"):
    val root = java.nio.file.Files.createTempDirectory("crq-script-put")
    val body = io.circe.Json.obj("source" -> io.circe.Json.fromString(validScript)).noSpaces
    val putJson = StrategyBackend.sourcePutJson(root, "momentum_top10", body)
    assert(putJson.contains(""""ok":true"""), putJson)
    assert(putJson.contains(""""valid":true"""), putJson)
    val readBack = StrategySourceStore.readText(root, "momentum_top10")
    assert(readBack.exists(_.contains("handle_data")))

  private def jsonEscape(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
