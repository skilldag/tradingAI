package crquant.script

import crquant.research.{ResearchRun, ResearchStore, RunStats}
import crquant.workshop.StrategyCatalog
import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.parser.*
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.time.Instant

final case class VersionIndexRecord(
    index: Int,
    scriptHash: String,
    hashHex: String,
    parentIndex: Option[Int],
    representativeRunId: String,
    publishedAt: Instant,
    deletedAt: Option[Instant] = None,
)

final case class VersionIndex(schemaVersion: Int = 1, versions: List[VersionIndexRecord] = Nil)

object VersionIndexRecord:
  given Encoder[VersionIndexRecord] = deriveEncoder
  given Decoder[VersionIndexRecord] = deriveDecoder

object VersionIndex:
  given Encoder[VersionIndex] = deriveEncoder
  given Decoder[VersionIndex] = deriveDecoder

final case class PublishedVersion(
    index: Int,
    hashHex: String,
    scriptHash: String,
    representativeRunId: String,
    publishedAt: Instant,
)

final case class VersionRunSummary(
    id: String,
    createdAt: Instant,
    stats: Option[RunStats],
    noteExcerpt: String,
)

final case class VersionEntry(
    index: Int,
    scriptHash: String,
    hashHex: String,
    publishedAt: Instant,
    versionBriefExcerpt: String,
    representativeRunId: Option[String],
    stats: Option[RunStats],
    hasSnapshot: Boolean,
    isCurrent: Boolean,
    parentIndex: Option[Int] = None,
    runs: List[VersionRunSummary] = Nil,
)

final case class VersionDetail(
    hashHex: String,
    scriptHash: String,
    source: Option[String],
    versionBrief: String,
    representativeRunId: Option[String],
    runIds: List[String],
    runs: List[VersionRunSummary],
    isCurrent: Boolean,
    readOnly: Boolean,
    hasSnapshot: Boolean,
)

final case class VersionListResult(
    versions: List[VersionEntry],
    isDraft: Boolean,
    draftRuns: List[VersionRunSummary],
)

/** 策略版本：version-index.json + snapshots + versions md */
object StrategyVersionStore:

  // ==================== 路径 ====================

  def indexPath(dataRoot: Path, strategyId: String): Path =
    StrategyInsightStore.strategyDir(dataRoot, strategyId).resolve("version-index.json")

  def snapshotPath(dataRoot: Path, strategyId: String, scriptHash: String): Path =
    StrategyInsightStore
      .strategyDir(dataRoot, strategyId)
      .resolve("snapshots")
      .resolve(s"${StrategyInsightStore.hashHex(scriptHash)}.sc")

  // ==================== 快照 ====================

  def ensureSnapshot(dataRoot: Path, strategyId: String, scriptHash: String, source: String): Unit =
    if scriptHash.isEmpty then return
    val p = snapshotPath(dataRoot, strategyId, scriptHash)
    if !Files.exists(p) then
      Files.createDirectories(p.getParent)
      Files.writeString(p, source)

  def readSnapshot(dataRoot: Path, strategyId: String, scriptHash: String): Option[String] =
    if scriptHash.isEmpty then None
    else
      val p = snapshotPath(dataRoot, strategyId, scriptHash)
      if Files.exists(p) then Some(Files.readString(p)) else None

  // ==================== index 读写 ====================

  def readIndex(dataRoot: Path, strategyId: String): VersionIndex =
    val p = indexPath(dataRoot, strategyId)
    if !Files.exists(p) then VersionIndex()
    else
      parse(Files.readString(p)).flatMap(_.as[VersionIndex]) match
        case Right(idx) => idx
        case Left(_)    => VersionIndex()

  def writeIndex(dataRoot: Path, strategyId: String, index: VersionIndex): Unit =
    Files.createDirectories(indexPath(dataRoot, strategyId).getParent)
    Files.writeString(indexPath(dataRoot, strategyId), index.asJson.spaces2)

  def activeRecords(index: VersionIndex): List[VersionIndexRecord] =
    index.versions.filter(_.deletedAt.isEmpty).sortBy(_.index)

  def isHashPublished(dataRoot: Path, strategyId: String, scriptHash: String): Boolean =
    val hex = StrategyInsightStore.hashHex(scriptHash)
    activeRecords(readIndex(dataRoot, strategyId)).exists(r => r.scriptHash == scriptHash || r.hashHex == hex)

  // ==================== 发布 / 删除 ====================

  def publishVersion(
      dataRoot: Path,
      strategyId: String,
      liveSource: String,
      parentIndex: Option[Int],
      versionBrief: String,
      runId: String,
      runNote: String,
  ): Either[String, PublishedVersion] =
    if !StrategyCatalog.isUserStrategy(dataRoot, strategyId) then
      Left("only user strategies can publish versions")
    else if versionBrief.trim.isEmpty || runNote.trim.isEmpty then
      Left("version brief or run note required")
    else
      val scriptHash = StrategySourceStore.hash(liveSource)
      val hashHex    = StrategyInsightStore.hashHex(scriptHash)
      if isHashPublished(dataRoot, strategyId, scriptHash) then Left("version already published")
      else
        val idx = readIndex(dataRoot, strategyId)
        parentIndex match
          case Some(p) if !activeRecords(idx).exists(_.index == p) => Left("unknown parent version")
          case _                                                   =>
            ResearchStore.get(dataRoot, runId) match
              case None                         => Left("invalid representative run")
              case Some(run) if run.stats.isEmpty => Left("invalid representative run")
              case Some(run) if !run.scriptHash.contains(scriptHash) => Left("invalid representative run")
              case Some(run) =>
                val nextIndex = idx.versions.map(_.index).maxOption.getOrElse(0) + 1
                val publishedAt = Instant.now()
                ensureSnapshot(dataRoot, strategyId, scriptHash, liveSource)
                StrategyInsightStore.writeVersionBrief(dataRoot, strategyId, scriptHash, versionBrief.trim)
                if run.note.trim != runNote.trim then ResearchStore.updateNote(dataRoot, runId, runNote.trim)
                val record = VersionIndexRecord(
                  index = nextIndex,
                  scriptHash = scriptHash,
                  hashHex = hashHex,
                  parentIndex = parentIndex,
                  representativeRunId = runId,
                  publishedAt = publishedAt,
                )
                writeIndex(dataRoot, strategyId, idx.copy(versions = idx.versions :+ record))
                Right(
                  PublishedVersion(
                    index = nextIndex,
                    hashHex = hashHex,
                    scriptHash = scriptHash,
                    representativeRunId = runId,
                    publishedAt = publishedAt,
                  )
                )

  def softDeleteVersion(dataRoot: Path, strategyId: String, index: Int): Either[String, Instant] =
    val idx    = readIndex(dataRoot, strategyId)
    val record = idx.versions.find(r => r.index == index && r.deletedAt.isEmpty)
    record match
      case None => Left(if idx.versions.exists(_.index == index) then "version already deleted" else "unknown version")
      case Some(r) =>
        val hasChild = activeRecords(idx).exists(_.parentIndex.contains(index))
        if hasChild then Left("cannot delete version with child versions")
        else
          val deletedAt = Instant.now()
          val updated = idx.versions.map(v =>
            if v.index == index then v.copy(deletedAt = Some(deletedAt)) else v
          )
          writeIndex(dataRoot, strategyId, idx.copy(versions = updated))
          Right(deletedAt)

  // ==================== 列表 / 详情 ====================

  def listVersions(dataRoot: Path, strategyId: String, currentSourceHash: String): VersionListResult =
    val idx        = readIndex(dataRoot, strategyId)
    val currentHex = StrategyInsightStore.hashHex(currentSourceHash)
    val isDraft    = currentSourceHash.nonEmpty && !isHashPublished(dataRoot, strategyId, currentSourceHash)
    val entries = activeRecords(idx).map { r =>
      val runOpt = ResearchStore.get(dataRoot, r.representativeRunId)
      VersionEntry(
        index = r.index,
        scriptHash = r.scriptHash,
        hashHex = r.hashHex,
        publishedAt = r.publishedAt,
        versionBriefExcerpt = excerpt(
          StrategyInsightStore.readVersionBrief(dataRoot, strategyId, r.scriptHash).getOrElse(""),
          48,
        ),
        representativeRunId = Some(r.representativeRunId),
        stats = runOpt.flatMap(_.stats),
        hasSnapshot = Files.exists(snapshotPath(dataRoot, strategyId, r.scriptHash)),
        isCurrent = r.hashHex == currentHex || r.scriptHash == currentSourceHash,
        parentIndex = r.parentIndex,
        runs = runsForScriptHash(dataRoot, strategyId, r.scriptHash),
      )
    }
    val draftRuns =
      if isDraft then runsForScriptHash(dataRoot, strategyId, currentSourceHash) else Nil
    VersionListResult(entries, isDraft, draftRuns)

  def getVersion(
      dataRoot: Path,
      strategyId: String,
      hashHex: String,
      liveSource: String,
      currentSourceHash: String,
  ): Either[String, VersionDetail] =
    val currentHex = StrategyInsightStore.hashHex(currentSourceHash)
    if hashHex != "current" then
      findActiveRecord(dataRoot, strategyId, hashHex) match
        case Some(r) =>
          val snap = readSnapshot(dataRoot, strategyId, r.scriptHash)
          val isCur = r.hashHex == currentHex || r.scriptHash == currentSourceHash
          val runs = runsForScriptHash(dataRoot, strategyId, r.scriptHash)
          Right(
            VersionDetail(
              hashHex = r.hashHex,
              scriptHash = r.scriptHash,
              source = snap,
              versionBrief = StrategyInsightStore.readVersionBrief(dataRoot, strategyId, r.scriptHash).getOrElse(""),
              representativeRunId = Some(r.representativeRunId),
              runIds = runs.map(_.id),
              runs = runs,
              isCurrent = isCur,
              readOnly = true,
              hasSnapshot = snap.isDefined,
            )
          )
        case None =>
          if recordByHashHex(readIndex(dataRoot, strategyId), hashHex).exists(_.deletedAt.isDefined) then
            Left(s"unknown version: $hashHex")
          else Left(s"unknown version: $hashHex")
    else
      val runs = runsForScriptHash(dataRoot, strategyId, currentSourceHash)
      Right(
        VersionDetail(
          hashHex = currentHex,
          scriptHash = currentSourceHash,
          source = Some(liveSource),
          versionBrief = StrategyInsightStore.readVersionBrief(dataRoot, strategyId, currentSourceHash).getOrElse(""),
          representativeRunId = repRunFromIndex(dataRoot, strategyId, currentSourceHash),
          runIds = runs.map(_.id),
          runs = runs,
          isCurrent = true,
          readOnly = false,
          hasSnapshot = Files.exists(snapshotPath(dataRoot, strategyId, currentSourceHash)),
        )
      )

  // ==================== 工具 ====================

  private def findActiveRecord(dataRoot: Path, strategyId: String, hashHex: String): Option[VersionIndexRecord] =
    activeRecords(readIndex(dataRoot, strategyId)).find(r => r.hashHex == hashHex)

  private def recordByHashHex(index: VersionIndex, hashHex: String): Option[VersionIndexRecord] =
    index.versions.find(r => r.hashHex == hashHex)

  private def repRunFromIndex(dataRoot: Path, strategyId: String, scriptHash: String): Option[String] =
    val hex = StrategyInsightStore.hashHex(scriptHash)
    activeRecords(readIndex(dataRoot, strategyId))
      .find(r => r.scriptHash == scriptHash || r.hashHex == hex)
      .map(_.representativeRunId)

  private def runsForScriptHash(dataRoot: Path, strategyId: String, scriptHash: String): List[VersionRunSummary] =
    if scriptHash.isEmpty then Nil
    else
      ResearchStore
        .listByStrategy(dataRoot, strategyId)
        .filter(r => r.scriptHash.contains(scriptHash))
        .sortBy(-_.createdAt.toEpochMilli)
        .map(toRunSummary)

  private def toRunSummary(r: ResearchRun): VersionRunSummary =
    VersionRunSummary(
      id = r.id,
      createdAt = r.createdAt,
      stats = r.stats,
      noteExcerpt = excerpt(r.note, 80),
    )

  private def excerpt(s: String, n: Int): String =
    val t = s.trim.replace("\n", " ")
    if t.isEmpty then ""
    else if t.length <= n then t
    else t.take(n) + "…"
