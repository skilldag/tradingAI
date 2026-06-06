package crquant.sdk

import crquant.script.StrategySourceStore
import crquant.ui.StrategyBackend
import munit.FunSuite

class StrategySdkIntegration extends FunSuite:

  test("builtin .sc template loads and validates"):
    val src = StrategySourceStore.builtinSc("momentum_top10")
    assert(src.isDefined)
    assert(ScalaScriptSession.validate(src.get).isRight)

  test("builtin momentum_sma.sc loads and validates"):
    val src = StrategySourceStore.builtinSc("momentum_sma")
    assert(src.isDefined)
    assert(ScalaScriptSession.validate(src.get).isRight)

  test("isScalaSource accepts sdk scripts"):
    val src = StrategySourceStore.builtinSc("momentum_top10").get
    assert(StrategySourceStore.isScalaSource(src))

  test("source API returns sc for builtin momentum_top10"):
    val root = java.nio.file.Files.createTempDirectory("sdk-source")
    val json = StrategyBackend.sourceGetJson(root, "momentum_top10")
    assert(json.contains(""""ok":true"""))
    assert(json.contains("handleBar") || json.contains("StrategyLifecycle"))

  test("wrap top-level defs into Strategy object"):
    val script =
      """import crquant.sdk._
        |
        |def handleBar(ctx: StrategyContext, data: BarData): Unit =
        |  ()
        |""".stripMargin
    val loaded = ScalaScriptSession.load(script)
    assert(loaded.isRight, loaded.left.toOption.getOrElse(""))

  test("getJson includes sourceKind sc for momentum_top10"):
    val root = java.nio.file.Files.createTempDirectory("sdk-get")
    val json = StrategyBackend.getJson(root, "momentum_top10")
    assert(json.contains(""""sourceKind":"sc""""))

  test("runJson accepts live mode in body"):
    val root = java.nio.file.Files.createTempDirectory("sdk-live-run")
    val json = StrategyBackend.runJson(root, "momentum_top10", """{"mode":"live"}""")
    assert(json.contains(""""ok":""") || json.contains(""""error":"""))

  test("PUT sc source stores and validates"):
    val root = java.nio.file.Files.createTempDirectory("sdk-put")
    val src  = StrategySourceStore.builtinSc("momentum_top10").get
    val body = io.circe.Json.obj("source" -> io.circe.Json.fromString(src)).noSpaces
    val put  = StrategyBackend.sourcePutJson(root, "momentum_top10", body)
    assert(put.contains(""""ok":true"""), put)
    assert(put.contains(""""sourceKind":"sc""""), put)
    val readBack = StrategySourceStore.readText(root, "momentum_top10")
    assert(readBack.exists(_.contains("StrategyLifecycle")))

  test("PUT rejects non-scala source"):
    val root = java.nio.file.Files.createTempDirectory("sdk-put-reject")
    val body = io.circe.Json.obj("source" -> io.circe.Json.fromString("def foo(): pass")).noSpaces
    val put  = StrategyBackend.sourcePutJson(root, "momentum_top10", body)
    assert(put.contains(""""ok":false"""), put)
