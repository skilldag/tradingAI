package crquant.script

import crquant.research.{ResearchJson, ResearchRun, RunArtifacts, RunParams, RunStats}
import crquant.ui.StrategyBackend
import munit.FunSuite
import java.nio.file.Files
import java.time.Instant

class StrategyVersionChipsIntegration extends FunSuite:

  test("version list snapshot and detail after publish"):
    val root     = Files.createTempDirectory("crq-version-chips")
    val dataRoot = root.resolve("data")
    val id       = "ver_test"

    assert(UserStrategyStore.create(dataRoot, "版本测试", id = Some(id)).isRight)
    val source1 = StrategySourceStore.read(root, id).getOrElse("")
    val hash1   = StrategySourceStore.hash(source1)

    val run1 = ResearchRun(
      id = "run_v1",
      createdAt = Instant.parse("2026-06-01T10:00:00Z"),
      kind = "backtest",
      projectId = "default",
      projectTitle = "test",
      params = RunParams("watchlist", 10, 20, "momentum"),
      specSnapshot = None,
      stats = Some(RunStats(0.12, 0.08, 0.85, 0.08, 42)),
      artifacts = RunArtifacts(),
      agentLink = None,
      note = "v1 归因",
      strategyId = Some(id),
      scriptHash = Some(hash1),
    )
    Files.createDirectories(dataRoot.resolve("research/runs"))
    Files.writeString(dataRoot.resolve("research/runs/run_v1.json"), ResearchJson.encodeRun(run1))

    assert(
      StrategyBackend.versionPublishJson(
        root,
        id,
        s"""{"parentIndex":null,"versionBrief":"v1 说明","runId":"run_v1","runNote":"v1 归因"}""",
      ).contains(""""ok":true""")
    )

    val source2 = source1.replace("topK = 5", "topK = 3")
    StrategySourceStore.write(root, id, source2)
    val hash2   = StrategySourceStore.hash(source2)
    val run2 = run1.copy(
      id = "run_v2",
      createdAt = Instant.parse("2026-06-05T10:00:00Z"),
      scriptHash = Some(hash2),
      stats = Some(RunStats(0.15, 0.09, 1.1, 0.07, 50)),
      note = "v2 归因",
    )
    Files.writeString(dataRoot.resolve("research/runs/run_v2.json"), ResearchJson.encodeRun(run2))

    assert(
      StrategyBackend.versionPublishJson(
        root,
        id,
        s"""{"parentIndex":1,"versionBrief":"v2 说明","runId":"run_v2","runNote":"v2 归因"}""",
      ).contains(""""ok":true""")
    )

    val listJson = StrategyBackend.versionsJson(root, id)
    assert(listJson.contains(""""ok":true"""))
    assert(listJson.contains(""""index":1"""))
    assert(listJson.contains(""""index":2"""))
    assert(listJson.contains("run_v1"))
    assert(listJson.contains("run_v2"))
    assert(listJson.contains(""""runs":["""))
    assert(listJson.contains("v1 归因"))
    assert(listJson.contains("v2 归因"))
    assert(listJson.contains(""""draftRuns":[]"""))
    assert(listJson.contains("publishedAt"))

    val hex1 = StrategyInsightStore.hashHex(hash1)
    val detailJson = StrategyBackend.versionGetJson(root, id, hex1)
    assert(detailJson.contains(""""ok":true"""))
    assert(detailJson.contains("topK = 5"))
    assert(detailJson.contains("run_v1"))
    assert(detailJson.contains(""""readOnly":true"""))

    val hex2 = StrategyInsightStore.hashHex(hash2)
    val detail2 = StrategyBackend.versionGetJson(root, id, hex2)
    assert(detail2.contains(""""ok":true"""))
    assert(detail2.contains("topK = 3"))
    assert(detail2.contains("run_v2"))
    assert(detail2.contains(""""isCurrent":true"""))
    assert(detail2.contains(""""readOnly":true"""))
