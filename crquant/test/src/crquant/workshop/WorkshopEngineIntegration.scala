package crquant.workshop

import crquant.actions.QuantActions
import munit.FunSuite
import java.nio.file.{Files, Paths}

class WorkshopEngineIntegration extends FunSuite:

  test("engine registry, compiler, and unsupported factor rejection when qlib present") {
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib.resolve("features/sh600519")), "skip: no ~/Downloads/qlib_bin")

    val caps = EngineRegistry.capabilitiesJson
    assert(caps.contains(""""id":"momentum""""))
    assert(caps.contains(""""id":"sma_cross""""))

    val root = Paths.get(sys.props.getOrElse("user.dir", ".")).toAbsolutePath.normalize
    assume(Files.isRegularFile(root.resolve("data/universe/watchlist.txt")), "skip: no watchlist")

    val pool = WorkshopJson.poolFromRoot(root)
    val spec = StrategySpec(
      name = "测试动量",
      selection = Some(SelectionSpec("momentum", Map("lookbackDays" -> 20), topK = 5)),
      timing = Some(TimingSpec("sma_cross", Map("fast" -> 5, "slow" -> 20, "size" -> 100))),
    )
    val compiled = StrategyCompiler.compile(spec, pool)
    assert(compiled.compilable)
    assert(compiled.uc2.exists(u => u.topK == 5 && u.factorId == "momentum"))
    assert(compiled.uc4.exists(_.fast == 5))

    val retCompiled = StrategyCompiler.compile(
      spec.copy(selection = Some(SelectionSpec("return", Map("lookbackDays" -> 30), topK = 3))),
      pool,
    )
    assert(retCompiled.compilable)
    assert(retCompiled.uc2.exists(u => u.factorId == "return" && u.lookbackDays == 30))

    val bad = StrategyCompiler.compile(
      spec.copy(selection = Some(SelectionSpec("low_volatility", Map.empty, topK = 5))),
      pool,
    )
    assert(!bad.compilable)
    assert(bad.blocks.find(_.id == "selection").exists(!_.ok))

    EngineRegistry.buildFactor("return", Map("lookbackDays" -> 20)) match
      case Right(f) => assert(f.name == "return20")
      case Left(e)  => fail(e)

    val scan = QuantActions.runScan(root, topK = 3, asOf = "", pool = "watchlist", lookback = 20, factorId = "return")
    assert(scan.ok, scan.output)
    assert(scan.output.contains("research run:"))
  }
