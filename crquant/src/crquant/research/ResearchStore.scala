package crquant.research

import crquant.backtest.PerformanceStats
import crquant.selection.{PortfolioBacktestResult, PortfolioTrade}
import java.nio.file.{Files, Path}
import java.time.{Instant, ZoneOffset}
import java.time.format.DateTimeFormatter
import java.util.UUID
import scala.util.Try

object ResearchStore:

  private val Ymd = DateTimeFormatter.ISO_LOCAL_DATE

  // ==================== 路径 ====================

  def researchRoot(dataRoot: Path): Path = dataRoot.resolve("research")

  def runsDir(dataRoot: Path): Path = researchRoot(dataRoot).resolve("runs")

  def curvesDir(dataRoot: Path): Path = researchRoot(dataRoot).resolve("curves")

  def tradesDir(dataRoot: Path): Path = researchRoot(dataRoot).resolve("trades")

  // ==================== 写入 ====================

  def appendBacktest(
      dataRoot: Path,
      params: RunParams,
      result: PortfolioBacktestResult,
      equityTimes: Vector[Instant],
      trades: Vector[PortfolioTrade] = Vector.empty,
      strategyId: Option[String] = None,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
      projectTitle: String = "",
      scriptHash: Option[String] = None,
  ): ResearchRun =
    val id    = newRunId()
    val dates = equityTimes.map(t => Ymd.format(t.atZone(ZoneOffset.UTC).toLocalDate))
    val curve = EquityCurveArtifact(id, dates, result.equityCurve)
    val curveRel = s"curves/$id.json"
    writeCurve(dataRoot, curve)
    val tradesRel =
      if trades.nonEmpty then
        TradesArtifact.write(dataRoot, TradesArtifact(id, trades))
        Some(s"trades/$id.json")
      else None
    val run = ResearchRun(
      id = id,
      createdAt = Instant.now(),
      kind = "backtest",
      projectId = "default",
      projectTitle = if projectTitle.nonEmpty then projectTitle else defaultProjectTitle(params),
      params = params,
      specSnapshot = None,
      stats = Some(RunStats.from(result.stats)),
      artifacts = RunArtifacts(equityCurve = Some(curveRel), selectionCsv = None, trades = tradesRel),
      agentLink = agentLink,
      note = "",
      strategyId = strategyId,
      isDefault = isDefault,
      scriptHash = scriptHash,
    )
    writeRun(dataRoot, run)
    run

  def appendLivePaper(
      dataRoot: Path,
      params: RunParams,
      result: crquant.sdk.PortfolioLiveResult,
      equityTimes: Vector[Instant],
      trades: Vector[PortfolioTrade] = Vector.empty,
      strategyId: Option[String] = None,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
      projectTitle: String = "",
      scriptHash: Option[String] = None,
  ): ResearchRun =
    val id    = newRunId()
    val dates = equityTimes.map(t => Ymd.format(t.atZone(ZoneOffset.UTC).toLocalDate))
    val curve = EquityCurveArtifact(id, dates, result.equityCurve)
    val curveRel = s"curves/$id.json"
    writeCurve(dataRoot, curve)
    val tradesRel =
      if trades.nonEmpty then
        TradesArtifact.write(dataRoot, TradesArtifact(id, trades))
        Some(s"trades/$id.json")
      else None
    val haltNote = result.haltReason.map(r => s"halted: $r").getOrElse("")
    val run = ResearchRun(
      id = id,
      createdAt = Instant.now(),
      kind = "live_paper",
      projectId = "default",
      projectTitle = if projectTitle.nonEmpty then projectTitle else defaultProjectTitle(params),
      params = params,
      specSnapshot = None,
      stats = Some(RunStats.from(result.stats)),
      artifacts = RunArtifacts(equityCurve = Some(curveRel), selectionCsv = None, trades = tradesRel),
      agentLink = agentLink,
      note = haltNote,
      strategyId = strategyId,
      isDefault = isDefault,
      scriptHash = scriptHash,
    )
    writeRun(dataRoot, run)
    run

  def appendScan(
      dataRoot: Path,
      params: RunParams,
      selectionCsv: Path,
      agentLink: Option[AgentLink] = None,
      projectTitle: String = "",
  ): ResearchRun =
    val id      = newRunId()
    val csvRel  = dataRoot.relativize(selectionCsv).toString.replace('\\', '/')
    val run = ResearchRun(
      id = id,
      createdAt = Instant.now(),
      kind = "scan",
      projectId = "default",
      projectTitle = if projectTitle.nonEmpty then projectTitle else defaultProjectTitle(params),
      params = params,
      specSnapshot = None,
      stats = None,
      artifacts = RunArtifacts(equityCurve = None, selectionCsv = Some(csvRel)),
      agentLink = agentLink,
      note = "",
    )
    writeRun(dataRoot, run)
    run

  def compare(dataRoot: Path, ids: List[String]): Either[String, List[(ResearchRun, Option[EquityCurveArtifact])]] =
    if ids.isEmpty then Left("runIds 不能为空")
    else if ids.size > 5 then Left("最多对比 5 条")
    else
      val pairs = ids.map { id =>
        ResearchStore.get(dataRoot, id).map(r => (r, getCurve(dataRoot, id)))
      }
      if pairs.contains(None) then Left("存在未知 run id")
      else Right(pairs.flatten.map { case (r, c) => (r, c) })

  def list(dataRoot: Path, strategyId: Option[String] = None): List[ResearchRun] =
    val all =
      val dir = runsDir(dataRoot)
      if !Files.isDirectory(dir) then Nil
      else
        Files.list(dir).toArray.map(_.asInstanceOf[Path]).flatMap { p =>
          if p.getFileName.toString.endsWith(".json") then
            Try(readRun(p)).toOption
          else None
        }.toList.sortBy(-_.createdAt.toEpochMilli)
    strategyId match
      case None    => all
      case Some(s) => all.filter(_.strategyId.contains(s))

  def listByStrategy(dataRoot: Path, strategyId: String): List[ResearchRun] =
    list(dataRoot, Some(strategyId))

  def get(dataRoot: Path, id: String): Option[ResearchRun] =
    val path = runPath(dataRoot, id)
    if Files.exists(path) then Try(readRun(path)).toOption else None

  def getTrades(dataRoot: Path, id: String): Option[TradesArtifact] =
    TradesArtifact.read(dataRoot, id)

  def getCurve(dataRoot: Path, id: String): Option[EquityCurveArtifact] =
    val path = curvesDir(dataRoot).resolve(s"$id.json")
    if Files.exists(path) then
      ResearchJson.decodeCurve(Files.readString(path)).toOption
    else None

  // ==================== 更新 / 删除 ====================

  def updateNote(dataRoot: Path, id: String, note: String): Either[String, Unit] =
    get(dataRoot, id) match
      case None    => Left(s"unknown run: $id")
      case Some(r) =>
        writeRun(dataRoot, r.copy(note = note))
        Right(())

  def delete(dataRoot: Path, id: String): Boolean =
    val runOk   = Files.deleteIfExists(runPath(dataRoot, id))
    val curveOk = Files.deleteIfExists(curvesDir(dataRoot).resolve(s"$id.json"))
    val tradesOk = Files.deleteIfExists(tradesDir(dataRoot).resolve(s"$id.json"))
    runOk || curveOk || tradesOk

  // ==================== 工具 ====================

  private def newRunId(): String =
    s"run_${UUID.randomUUID().toString.replace("-", "").take(12)}"

  private def defaultProjectTitle(params: RunParams): String =
    s"${params.pool} ${params.factorId} lb${params.lookbackDays}"

  private def runPath(dataRoot: Path, id: String): Path =
    runsDir(dataRoot).resolve(s"$id.json")

  private def writeRun(dataRoot: Path, run: ResearchRun): Unit =
    Files.createDirectories(runsDir(dataRoot))
    Files.writeString(runPath(dataRoot, run.id), ResearchJson.encodeRun(run))

  private def writeCurve(dataRoot: Path, curve: EquityCurveArtifact): Unit =
    Files.createDirectories(curvesDir(dataRoot))
    Files.writeString(curvesDir(dataRoot).resolve(s"${curve.runId}.json"), ResearchJson.encodeCurve(curve))

  private def readRun(path: Path): ResearchRun =
    ResearchJson.decodeRun(Files.readString(path)) match
      case Right(r) => r
      case Left(msg) => throw new IllegalArgumentException(s"$path: $msg")
