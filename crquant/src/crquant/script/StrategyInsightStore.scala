package crquant.script

import crquant.actions.QuantActions
import crquant.research.{EquityCurveArtifact, ResearchRun, ResearchStore, RunStats, TradesArtifact}
import crquant.workshop.StrategyCatalog
import java.nio.file.{Files, Path}
import java.time.Instant

final case class InsightTimelineRun(
    id: String,
    createdAt: Instant,
    stats: Option[RunStats],
    noteExcerpt: String,
)

final case class InsightTimelineGroup(
    scriptHash: String,
    versionBrief: String,
    firstSeen: Instant,
    runs: List[InsightTimelineRun],
)

/** 策略洞察笔记：brief / version brief / timeline / 分析上下文 */
object StrategyInsightStore:

  // ==================== 路径 ====================

  def hashHex(scriptHash: String): String =
    if scriptHash.startsWith("sha256:") then scriptHash.drop(7) else scriptHash

  def strategyDir(dataRoot: Path, strategyId: String): Path =
    StrategySourceStore.strategiesDir(dataRoot).resolve(strategyId)

  def briefPath(dataRoot: Path, strategyId: String): Path =
    strategyDir(dataRoot, strategyId).resolve("brief.md")

  def versionPath(dataRoot: Path, strategyId: String, scriptHash: String): Path =
    strategyDir(dataRoot, strategyId).resolve("versions").resolve(s"${hashHex(scriptHash)}.md")

  // ==================== 读写 ====================

  def readBrief(dataRoot: Path, strategyId: String): Option[String] =
    val p = briefPath(dataRoot, strategyId)
    if Files.exists(p) then Some(Files.readString(p)) else None

  def writeBrief(dataRoot: Path, strategyId: String, text: String): Unit =
    Files.createDirectories(strategyDir(dataRoot, strategyId))
    Files.writeString(briefPath(dataRoot, strategyId), text)

  def readVersionBrief(dataRoot: Path, strategyId: String, scriptHash: String): Option[String] =
    if scriptHash == "unknown" then None
    else
      val p = versionPath(dataRoot, strategyId, scriptHash)
      if Files.exists(p) then Some(Files.readString(p)) else None

  def writeVersionBrief(dataRoot: Path, strategyId: String, scriptHash: String, text: String): Unit =
    Files.createDirectories(versionPath(dataRoot, strategyId, scriptHash).getParent)
    Files.writeString(versionPath(dataRoot, strategyId, scriptHash), text)

  // ==================== 时间线 ====================

  def buildTimeline(dataRoot: Path, strategyId: String): List[InsightTimelineGroup] =
    val runs = ResearchStore.listByStrategy(dataRoot, strategyId)
    runs
      .groupBy(_.scriptHash.getOrElse("unknown"))
      .toList
      .sortBy(-_._2.map(_.createdAt.toEpochMilli).maxOption.getOrElse(0L))
      .map { case (hash, rs) =>
        val sorted = rs.sortBy(-_.createdAt.toEpochMilli)
        InsightTimelineGroup(
          scriptHash = hash,
          versionBrief = readVersionBrief(dataRoot, strategyId, hash).getOrElse(""),
          firstSeen = sorted.map(_.createdAt).minBy(_.toEpochMilli),
          runs = sorted.map(toTimelineRun),
        )
      }

  private def toTimelineRun(r: ResearchRun): InsightTimelineRun =
    InsightTimelineRun(
      id = r.id,
      createdAt = r.createdAt,
      stats = r.stats,
      noteExcerpt = excerpt(r.note, 80),
    )

  // ==================== 分析上下文 ====================

  def buildContextMarkdown(root: Path, strategyId: String, runId: Option[String]): Either[String, String] =
    val dataRoot = root.resolve("data")
    StrategyCatalog.resolve(dataRoot, strategyId) match
      case None => Left(s"unknown strategy: $strategyId")
      case Some(entry) =>
        val source     = StrategySourceStore.readText(root, strategyId).getOrElse("")
        val sourceHash = StrategySourceStore.hash(source)
        val defaultRunId = StrategyCatalog.defaultRunId(dataRoot, strategyId).orElse(entry.defaultRunId)
        val resolvedRunId = runId.orElse(defaultRunId)
        val runOpt        = resolvedRunId.flatMap(ResearchStore.get(dataRoot, _))
        val defaultRunScriptHash = defaultRunId.flatMap(rid => ResearchStore.get(dataRoot, rid).flatMap(_.scriptHash))
        val sourceStale = defaultRunScriptHash.exists(_ != sourceHash)
        val brief       = readBrief(dataRoot, strategyId)
        val versionBrief = readVersionBrief(dataRoot, strategyId, sourceHash)
        Right(
          assembleContext(
            root = root,
            dataRoot = dataRoot,
            entry = entry,
            strategyId = strategyId,
            source = source,
            sourceHash = sourceHash,
            sourceStale = sourceStale,
            runOpt = runOpt,
            brief = brief,
            versionBrief = versionBrief,
            specText = StrategyCatalog.sourceText(entry),
          )
        )

  private def assembleContext(
      root: Path,
      dataRoot: Path,
      entry: crquant.workshop.StrategyCatalogEntry,
      strategyId: String,
      source: String,
      sourceHash: String,
      sourceStale: Boolean,
      runOpt: Option[ResearchRun],
      brief: Option[String],
      versionBrief: Option[String],
      specText: String,
  ): String =
    val b = StringBuilder()
    b.append("# 策略分析请求\n\n")
    b.append("请从逻辑、风险、改进方向分析以下量化策略。\n\n")

    b.append("## 策略身份\n\n")
    b.append(s"- id: $strategyId\n")
    b.append(s"- title: ${entry.title}\n")
    b.append(s"- tags: ${entry.tags.mkString(", ")}\n")
    b.append(s"- risk: ${entry.risk}\n")
    b.append(s"- summary: ${entry.summary}\n\n")

    b.append("## 数据池\n\n")
    b.append(s"- defaultPool: ${entry.defaultPool}\n")
    val symbols = QuantActions.readWatchlist(root).take(50)
    if symbols.nonEmpty then
      b.append(s"- symbols (${symbols.size}): ${symbols.mkString(", ")}\n")
      if QuantActions.readWatchlist(root).size > 50 then b.append("- …（仅列前 50）\n")
    else b.append("- symbols: （池为空）\n")
    b.append("\n")

    b.append("## 策略逻辑\n\n")
    b.append(s"- sourceHash: $sourceHash\n")
    if sourceStale then b.append("- ⚠ sourceStale: 当前源码与默认回测所用版本不一致\n")
    b.append("\n### Spec 可读块\n\n```\n").append(specText).append("\n```\n\n")
    b.append("### 源码 (.sc)\n\n```scala\n").append(source).append("\n```\n\n")

    runOpt match
      case None =>
        b.append("## 回测结果\n\n尚无选中 run，请先运行回测。\n\n")
      case Some(run) =>
        appendRunSection(b, dataRoot, run, sourceStale)

    b.append("## 已有笔记\n\n")
    b.append("### 策略总述\n\n").append(brief.getOrElse("（空）")).append("\n\n")
    b.append("### 当前版本描述\n\n").append(versionBrief.getOrElse("（空）")).append("\n\n")
    b.append("### 本次 run 归因\n\n").append(runOpt.map(_.note).filter(_.nonEmpty).getOrElse("（空）")).append("\n")
    b.toString()

  private def appendRunSection(b: StringBuilder, dataRoot: Path, run: ResearchRun, sourceStale: Boolean): Unit =
    b.append(s"## 回测结果 (run: ${run.id})\n\n")
    if sourceStale then b.append("> 绩效可能基于旧版 scriptHash\n\n")
    b.append(s"- kind: ${run.kind}\n")
    b.append(s"- createdAt: ${run.createdAt}\n")
    b.append(s"- scriptHash: ${run.scriptHash.getOrElse("unknown")}\n")
    val p = run.params
    b.append(s"- params: pool=${p.pool} topK=${p.topK} lookback=${p.lookbackDays} factor=${p.factorId}\n")
    run.stats.foreach { st =>
      b.append(
        s"- stats: totalReturn=${st.totalReturn} annualized=${st.annualizedReturn} " +
          s"sharpe=${st.sharpeRatio} maxDD=${st.maxDrawdown} trades=${st.tradeCount}\n"
      )
    }
    b.append("\n")
    ResearchStore.getCurve(dataRoot, run.id).foreach(c => appendCurveSample(b, c))
    ResearchStore.getTrades(dataRoot, run.id).foreach(t => appendTradesSample(b, t))
    b.append("\n")

  private def appendCurveSample(b: StringBuilder, curve: EquityCurveArtifact): Unit =
    val n = curve.values.size
    if n == 0 then return
    val idx =
      if n <= 15 then (0 until n).toVector
      else
        val head = (0 until 5).toVector
        val mid  = (2 until 7).map(i => n / 2 - 3 + i).toVector
        val tail = (n - 5 until n).toVector
        (head ++ mid ++ tail).distinct.sorted
    b.append("### 净值采样\n\n")
    idx.foreach { i =>
      val d = curve.dates.lift(i).getOrElse("?")
      val v = curve.values.lift(i).getOrElse(0.0)
      b.append(s"- $d: $v\n")
    }
    b.append("\n")

  private def appendTradesSample(b: StringBuilder, trades: TradesArtifact): Unit =
    if trades.trades.isEmpty then return
    b.append("### 成交摘要（前 20 笔）\n\n")
    trades.trades.take(20).foreach { t =>
      b.append(s"- ${t.symbol} ${t.side} ${t.size} @ ${t.price} fee=${t.commission}\n")
    }
    if trades.trades.size > 20 then b.append(s"- …共 ${trades.trades.size} 笔\n")
    b.append("\n")

  private def excerpt(s: String, n: Int): String =
    val t = s.trim
    if t.isEmpty then ""
    else if t.length <= n then t
    else t.take(n) + "…"
