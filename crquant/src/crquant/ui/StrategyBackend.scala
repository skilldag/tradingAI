package crquant.ui

import crquant.research.{ResearchJson, ResearchStore}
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
        val dataRoot = root.resolve("data")
        val defaultRunId = StrategyCatalog.defaultRunId(dataRoot, id).orElse(entry.defaultRunId)
        val specJson     = specToJson(entry.spec)
        val src          = UiJson.esc(StrategyCatalog.sourceText(entry))
        s"""{"ok":true,"strategy":{"id":"${entry.id}","title":"${UiJson.esc(entry.title)}","tags":${tagsJson(entry.tags)},"risk":"${UiJson.esc(entry.risk)}","summary":"${UiJson.esc(entry.summary)}","interpretation":"${UiJson.esc(entry.interpretation)}"},"spec":$specJson,"sourceText":"$src","defaultRunId":${defaultRunId.map(r => s""""$r"""").getOrElse("null")},"defaultPool":"${UiJson.esc(entry.defaultPool)}"}"""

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
        StrategyRunner.runBacktest(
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
            s"""{"ok":true,"runId":"${run.id}","stats":{"totalReturn":${st.totalReturn},"annualizedReturn":${st.annualizedReturn},"sharpeRatio":${st.sharpeRatio},"maxDrawdown":${st.maxDrawdown},"tradeCount":${st.tradeCount}}}"""

  private def parseOverrides(body: String): RunOverrides =
    val cur = io.circe.parser.parse(body).toOption.flatMap(_.asObject)
    RunOverrides(
      pool = cur.flatMap(_("pool")).flatMap(_.asString),
      topK = cur.flatMap(_("topK")).flatMap(_.asNumber).flatMap(_.toInt),
      lookbackDays = cur.flatMap(_("lookbackDays")).flatMap(_.asNumber).flatMap(_.toInt),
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
