package crquant.ui

import crquant.research.{ResearchJson, ResearchStore}
import crquant.script.{CrqValidator, SourceKind, StrategySourceStore}
import crquant.sdk.{PlotArtifact, ScalaScriptSession, SdkRegistry}
import crquant.workshop.{RunOverrides, StrategyCatalog, StrategyRunner, StrategySpec}
import java.nio.file.Path

object StrategyBackend:

  def listJson(root: Path): String =
    val dataRoot = root.resolve("data")
    val items = StrategyCatalog.entries.map { e =>
      val kpi = StrategyCatalog.summaryKpi(dataRoot, e.id)
      val kpiJson = kpi match
        case None =>
          "null"
        case Some(k) =>
          s"""{"totalReturn":${k.totalReturn},"sharpeRatio":${k.sharpeRatio},"maxDrawdown":${k.maxDrawdown}}"""
      val tags = e.tags.map(t => s""""${UiJson.esc(t)}"""").mkString(",")
      s"""{"id":"${e.id}","title":"${UiJson.esc(e.title)}","tags":[$tags],"risk":"${UiJson.esc(e.risk)}","summary":"${UiJson.esc(e.summary)}","summaryKpi":$kpiJson}"""
    }
    s"""{"ok":true,"strategies":[${items.mkString(",")}]}"""

  def getJson(root: Path, id: String): String =
    StrategyCatalog.get(id) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(id)}"}"""
      case Some(entry) =>
        val dataRoot     = root.resolve("data")
        val defaultRunId = StrategyCatalog.defaultRunId(dataRoot, id).orElse(entry.defaultRunId)
        val specJson     = specToJson(entry.spec)
        val source       = StrategySourceStore.readText(root, id).getOrElse("")
        val sourceHash   = StrategySourceStore.hash(source)
        val sourceKind   = StrategySourceStore.detectKind(source) match
          case SourceKind.Scala => "sc"
          case SourceKind.Crq   => "crq"
        val defaultRunScriptHash = defaultRunId.flatMap(rid => ResearchStore.get(dataRoot, rid).flatMap(_.scriptHash))
        val sourceStale = defaultRunScriptHash.exists(_ != sourceHash)
        val srcEsc       = UiJson.esc(source)
        val drHashJson   = defaultRunScriptHash.map(h => s""""${UiJson.esc(h)}"""").getOrElse("null")
        s"""{"ok":true,"strategy":{"id":"${entry.id}","title":"${UiJson.esc(entry.title)}","tags":${tagsJson(entry.tags)},"risk":"${UiJson.esc(entry.risk)}","summary":"${UiJson.esc(entry.summary)}","interpretation":"${UiJson.esc(entry.interpretation)}"},"spec":$specJson,"source":"$srcEsc","sourceHash":"$sourceHash","sourceKind":"$sourceKind","sourceStale":$sourceStale,"defaultRunScriptHash":$drHashJson,"defaultRunId":${defaultRunId.map(r => s""""$r"""").getOrElse("null")},"defaultPool":"${UiJson.esc(entry.defaultPool)}"}"""

  def runsJson(root: Path, strategyId: String): String =
    StrategyCatalog.get(strategyId) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(strategyId)}"}"""
      case Some(_) =>
        val runs = ResearchStore.listByStrategy(root.resolve("data"), strategyId)
        s"""{"ok":true,"runs":${ResearchJson.runsListJson(runs)}}"""

  def runJson(root: Path, strategyId: String, body: String): String =
    StrategyCatalog.get(strategyId) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(strategyId)}"}"""
      case Some(entry) =>
        val overrides = parseOverrides(body)
        StrategyRunner.run(
          root,
          entry,
          overrides,
          strategyId,
          isDefault = false,
          agentLink = ResearchBackend.currentAgentLink,
        ) match
          case Left(msg) =>
            s"""{"ok":false,"error":"${UiJson.esc(msg)}"}"""
          case Right(run) =>
            val st = run.stats.getOrElse(
              crquant.research.RunStats(0, 0, 0, 0, 0)
            )
            s"""{"ok":true,"runId":"${run.id}","kind":"${UiJson.esc(run.kind)}","note":${run.note match { case n if n.nonEmpty => s""""${UiJson.esc(n)}""""; case _ => "null" }},"stats":{"totalReturn":${st.totalReturn},"annualizedReturn":${st.annualizedReturn},"sharpeRatio":${st.sharpeRatio},"maxDrawdown":${st.maxDrawdown},"tradeCount":${st.tradeCount}},"scriptHash":${run.scriptHash.map(h => s""""${UiJson.esc(h)}"""").getOrElse("null")}}"""

  def sourceGetJson(root: Path, id: String): String =
    StrategyCatalog.get(id) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(id)}"}"""
      case Some(_) =>
        StrategySourceStore.read(root, id) match
          case Left(err) =>
            s"""{"ok":false,"error":"${UiJson.esc(err)}"}"""
          case Right((source, kind)) =>
            val (valid, errs) = validateSource(source, kind)
            val errJson = errs.map(e => s"""{"line":${e._1},"col":${e._2},"msg":"${UiJson.esc(e._3)}"}""").mkString("[", ",", "]")
            val ext = if kind == SourceKind.Scala then "sc" else "crq"
            s"""{"ok":true,"source":"${UiJson.esc(source)}","sourceHash":"${StrategySourceStore.hash(source)}","sourceKind":"$ext","valid":$valid,"errors":$errJson}"""

  def sourcePutJson(root: Path, id: String, body: String): String =
    StrategyCatalog.get(id) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(id)}"}"""
      case Some(_) =>
        val source = io.circe.parser.parse(body).toOption.flatMap(_.hcursor.get[String]("source").toOption).getOrElse("")
        if source.isEmpty then return s"""{"ok":false,"error":"source 不能为空"}"""
        val kind = StrategySourceStore.detectKind(source)
        val (valid, errs) = validateSource(source, kind)
        StrategySourceStore.write(root, id, source) match
          case Left(err) => s"""{"ok":false,"error":"${UiJson.esc(err)}"}"""
          case Right(_)  =>
            val errJson = errs.map(e => s"""{"line":${e._1},"col":${e._2},"msg":"${UiJson.esc(e._3)}"}""").mkString("[", ",", "]")
            val ext = if kind == SourceKind.Scala then "sc" else "crq"
            s"""{"ok":true,"valid":$valid,"sourceKind":"$ext","sourceHash":"${StrategySourceStore.hash(source)}","errors":$errJson}"""

  def scriptApiJson: String = SdkRegistry.apiDocJson

  def plotsListJson(root: Path, strategyId: String): String =
    StrategyCatalog.get(strategyId) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(strategyId)}"}"""
      case Some(_) =>
        PlotArtifact.list(root.resolve("data"), strategyId) match
          case Left(err) =>
            s"""{"ok":false,"error":"${UiJson.esc(err)}"}"""
          case Right(metas) =>
            val items = metas.map { m =>
              s"""{"file":"${UiJson.esc(m.file)}","title":"${UiJson.esc(m.title)}","createdAt":"${UiJson.esc(m.createdAt)}","schemaVersion":${m.schemaVersion}}"""
            }
            s"""{"ok":true,"plots":[${items.mkString(",")}]}"""

  def plotGetJson(root: Path, strategyId: String, fileName: String): String =
    StrategyCatalog.get(strategyId) match
      case None =>
        s"""{"ok":false,"error":"unknown strategy: ${UiJson.esc(strategyId)}"}"""
      case Some(_) =>
        PlotArtifact.read(root.resolve("data"), strategyId, fileName) match
          case Left(err) =>
            s"""{"ok":false,"error":"${UiJson.esc(err)}"}"""
          case Right(raw) =>
            s"""{"ok":true,"plot":$raw}"""

  private def validateSource(source: String, kind: SourceKind): (Boolean, List[(Int, Int, String)]) =
    kind match
      case SourceKind.Scala =>
        ScalaScriptSession.validate(source) match
          case Right(_)  => (true, Nil)
          case Left(msg) => (false, List((1, 0, msg)))
      case SourceKind.Crq =>
        val (_, v) = CrqValidator.validateSource(source)
        (v.ok, v.errors.map(e => (e.line, e.col, e.msg)))

  private def parseOverrides(body: String): RunOverrides =
    val cur = io.circe.parser.parse(body).toOption.flatMap(_.asObject)
    RunOverrides(
      pool = cur.flatMap(_("pool")).flatMap(_.asString),
      topK = cur.flatMap(_("topK")).flatMap(_.asNumber).flatMap(_.toInt),
      lookbackDays = cur.flatMap(_("lookbackDays")).flatMap(_.asNumber).flatMap(_.toInt),
      mode = cur.flatMap(_("mode")).flatMap(_.asString),
    )

  private def tagsJson(tags: List[String]): String =
    tags.map(t => s""""${UiJson.esc(t)}"""").mkString("[", ",", "]")

  private def specToJson(spec: StrategySpec): String =
    val sel = spec.selection.map { s =>
      val ps = s.params.map { case (k, v) => s""""$k":$v""" }.mkString(",")
      s"""{"factorId":"${s.factorId}","params":{$ps},"topK":${s.topK}}"""
    }.getOrElse("null")
    val tim = spec.timing.map { t =>
      val ps = t.params.map { case (k, v) => s""""$k":$v""" }.mkString(",")
      s"""{"strategyId":"${t.strategyId}","params":{$ps}}"""
    }.getOrElse("null")
    s"""{"name":"${UiJson.esc(spec.name)}","selection":$sel,"timing":$tim,"source":"${UiJson.esc(spec.source)}"}"""
