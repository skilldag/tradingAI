package crquant.script

import crquant.research.{ResearchJson, ResearchRun, RunArtifacts, RunParams, RunStats}
import crquant.ui.StrategyBackend
import munit.FunSuite
import java.nio.file.Files

class StrategyVersionPublishIntegration extends FunSuite:

  test("publish list delete and child guard"):
    val root     = Files.createTempDirectory("crq-version-publish")
    val dataRoot = root.resolve("data")
    val id       = "pub_test"

    assert(UserStrategyStore.create(dataRoot, "发布测试", id = Some(id)).isRight)
    val source1 = StrategySourceStore.read(root, id).getOrElse("")
    val hash1   = StrategySourceStore.hash(source1)

    val run1 = ResearchRun(
      id = "run_pub1",
      createdAt = java.time.Instant.parse("2026-06-01T10:00:00Z"),
      kind = "backtest",
      projectId = "default",
      projectTitle = "test",
      params = RunParams("watchlist", 10, 20, "momentum"),
      specSnapshot = None,
      stats = Some(RunStats(0.12, 0.08, 0.85, 0.08, 42)),
      artifacts = RunArtifacts(),
      agentLink = None,
      note = "",
      strategyId = Some(id),
      scriptHash = Some(hash1),
    )
    Files.createDirectories(dataRoot.resolve("research/runs"))
    Files.writeString(dataRoot.resolve("research/runs/run_pub1.json"), ResearchJson.encodeRun(run1))

    val list0 = StrategyBackend.versionsJson(root, id)
    assert(list0.contains(""""ok":true"""))
    assert(list0.contains(""""isDraft":true"""))
    assert(list0.contains("run_pub1"))
    assert(list0.contains(""""draftRuns":["""))
    assert(!list0.contains(""""index":1"""))
    assert(!Files.exists(StrategyVersionStore.snapshotPath(dataRoot, id, hash1)))

    val pub1 = StrategyBackend.versionPublishJson(
      root,
      id,
      s"""{"parentIndex":null,"versionBrief":"初版说明","runId":"run_pub1","runNote":"夏普 0.85"}""",
    )
    assert(pub1.contains(""""ok":true"""))
    assert(pub1.contains(""""index":1"""))
    assert(Files.exists(StrategyVersionStore.snapshotPath(dataRoot, id, hash1)))
    assert(StrategyInsightStore.readVersionBrief(dataRoot, id, hash1).contains("初版说明"))

    val dup = StrategyBackend.versionPublishJson(
      root,
      id,
      s"""{"parentIndex":null,"versionBrief":"重复","runId":"run_pub1","runNote":"x"}""",
    )
    assert(dup.contains("version already published"))

    val source2 = source1.replace("topK = 5", "topK = 3")
    StrategySourceStore.write(root, id, source2)
    val hash2 = StrategySourceStore.hash(source2)
    val run2 = run1.copy(
      id = "run_pub2",
      createdAt = java.time.Instant.parse("2026-06-05T10:00:00Z"),
      scriptHash = Some(hash2),
      stats = Some(RunStats(0.15, 0.09, 1.1, 0.07, 50)),
      note = "v2 归因",
    )
    Files.writeString(dataRoot.resolve("research/runs/run_pub2.json"), ResearchJson.encodeRun(run2))

    val list1 = StrategyBackend.versionsJson(root, id)
    assert(list1.contains(""""index":1"""))
    assert(!list1.contains(""""index":2"""))
    assert(list1.contains(""""isDraft":true"""))
    assert(list1.contains("run_pub2"))
    assert(list1.contains(""""draftRuns":["""))

    val pub2 = StrategyBackend.versionPublishJson(
      root,
      id,
      s"""{"parentIndex":1,"versionBrief":"加入择时","runId":"run_pub2","runNote":"夏普 1.1"}""",
    )
    assert(pub2.contains(""""ok":true"""))
    assert(pub2.contains(""""index":2"""))

    val hex2 = StrategyInsightStore.hashHex(hash2)
    val detail = StrategyBackend.versionGetJson(root, id, hex2)
    assert(detail.contains(""""ok":true"""))
    assert(detail.contains("run_pub2"))
    assert(detail.contains("topK = 3"))

    val del1Blocked = StrategyBackend.versionDeleteJson(root, id, "1")
    assert(del1Blocked.contains("cannot delete version with child versions"))

    val del2 = StrategyBackend.versionDeleteJson(root, id, "2")
    assert(del2.contains(""""ok":true"""))
    val listAfterDel = StrategyBackend.versionsJson(root, id)
    assert(!listAfterDel.contains(""""index":2"""))
    assert(Files.exists(StrategyVersionStore.snapshotPath(dataRoot, id, hash2)))

    val del1 = StrategyBackend.versionDeleteJson(root, id, "1")
    assert(del1.contains(""""ok":true"""))

    val del2Again = StrategyBackend.versionDeleteJson(root, id, "2")
    assert(del2Again.contains("version already deleted"))

    val gone = StrategyBackend.versionGetJson(root, id, hex2)
    assert(gone.contains(""""ok":false"""))
