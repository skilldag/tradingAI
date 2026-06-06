package crquant.script

import crquant.research.{ResearchJson, ResearchRun, RunArtifacts, RunParams, RunStats}
import crquant.ui.StrategyBackend
import munit.FunSuite
import java.nio.file.Files
import java.time.Instant

class StrategyInsightIntegration extends FunSuite:

  test("insight brief version timeline and context"):
    val root     = Files.createTempDirectory("crq-insight")
    val dataRoot = root.resolve("data")
    val id       = "insight_test"

    assert(UserStrategyStore.create(dataRoot, "洞察测试", id = Some(id)).isRight)

    val scriptHash = "sha256:" + "a" * 64
    StrategyInsightStore.writeBrief(dataRoot, id, "## 总述\n动量策略")
    StrategyInsightStore.writeVersionBrief(dataRoot, id, scriptHash, "初版 lookback=20")

    val run = ResearchRun(
      id = "run_insight01",
      createdAt = Instant.parse("2026-06-01T10:00:00Z"),
      kind = "backtest",
      projectId = "default",
      projectTitle = "test",
      params = RunParams("watchlist", 10, 20, "momentum"),
      specSnapshot = None,
      stats = Some(RunStats(0.12, 0.08, 0.85, 0.08, 42)),
      artifacts = RunArtifacts(),
      agentLink = None,
      note = "回撤集中在 1 月",
      strategyId = Some(id),
      scriptHash = Some(scriptHash),
    )
    Files.createDirectories(dataRoot.resolve("research/runs"))
    Files.writeString(
      dataRoot.resolve("research/runs/run_insight01.json"),
      ResearchJson.encodeRun(run),
    )

    val insightJson = StrategyBackend.insightJson(root, id)
    assert(insightJson.contains(""""ok":true"""))
    assert(insightJson.contains("动量策略"))
    assert(insightJson.contains("初版 lookback=20"))
    assert(insightJson.contains("run_insight01"))
    assert(insightJson.contains("回撤集中在"))

    val putBrief = StrategyBackend.insightBriefPutJson(root, id, """{"brief":"更新总述"}""")
    assert(putBrief.contains(""""ok":true"""))
    assert(StrategyInsightStore.readBrief(dataRoot, id).contains("更新总述"))

    val putVersion = StrategyBackend.insightVersionPutJson(
      root,
      id,
      s"""{"scriptHash":"$scriptHash","brief":"v2 描述"}""",
    )
    assert(putVersion.contains(""""ok":true"""))
    assert(StrategyInsightStore.readVersionBrief(dataRoot, id, scriptHash).contains("v2 描述"))

    val ctxJson = StrategyBackend.insightContextJson(root, id, Some("run_insight01"))
    assert(ctxJson.contains(""""ok":true"""))
    assert(ctxJson.contains("策略分析请求"))
    assert(ctxJson.contains("insight_test"))
    assert(ctxJson.contains("totalReturn"))
    assert(ctxJson.contains("更新总述"))
