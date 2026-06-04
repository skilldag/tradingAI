package crquant.workshop

import crquant.actions.QuantActions
import munit.FunSuite
import java.nio.file.Files

class WorkshopEngineIntegration extends FunSuite:

  test("engine registry, compiler, and unsupported factor rejection"):
    val caps = EngineRegistry.capabilitiesJson
    assert(caps.contains(""""id":"momentum""""))
    assert(caps.contains(""""id":"sma_cross""""))

    val root = Files.createTempDirectory("crq-workshop")
    val uni  = root.resolve("data/universe")
    Files.createDirectories(uni)
    Files.writeString(uni.resolve("watchlist.txt"), "000001\n600519\n")
    Files.createDirectories(root.resolve("data/daily/qfq"))
    Files.writeString(root.resolve("data/daily/qfq/000001.csv"), "time,open,high,low,close,volume\n")
    Files.writeString(root.resolve("data/daily/qfq/600519.csv"), "time,open,high,low,close,volume\n")

    val pool = WorkshopJson.poolFromRoot(root)
    val spec = StrategySpec(
      name = "测试动量",
      selection = Some(SelectionSpec("momentum", Map("lookbackDays" -> 20), topK = 5)),
      timing = Some(TimingSpec("sma_cross", Map("fast" -> 5, "slow" -> 20, "size" -> 100))),
    )
    val compiled = StrategyCompiler.compile(spec, pool)
    assert(compiled.compilable)
    assert(compiled.uc2.exists(_.topK == 5))
    assert(compiled.uc4.exists(_.fast == 5))

    val bad = StrategyCompiler.compile(
      spec.copy(selection = Some(SelectionSpec("low_volatility", Map.empty, topK = 5))),
      pool,
    )
    assert(!bad.compilable)
    assert(bad.blocks.find(_.id == "selection").exists(!_.ok))

    EngineRegistry.buildFactor("momentum", Map("lookbackDays" -> 20)) match
      case Right(f) => assert(f.name == "momentum20")
      case Left(e)    => fail(e)

    assert(QuantActions.readWatchlist(root).size == 2)
