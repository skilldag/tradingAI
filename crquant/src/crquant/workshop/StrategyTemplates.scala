package crquant.workshop

/** 内置策略模板 — id 必须来自 EngineRegistry */
object StrategyTemplates:

  final case class Template(
      id: String,
      title: String,
      tags: List[String],
      risk: String,
      spec: StrategySpec
  )

  val all: List[Template] = List(
    Template(
      id = "momentum_top10",
      title = "动量 Top10",
      tags = List("趋势跟随", "选股"),
      risk = "中",
      spec = StrategySpec(
        name = "动量 Top10",
        selection = Some(SelectionSpec("momentum", Map("lookbackDays" -> 20), topK = 10)),
        source = "template",
      ),
    ),
    Template(
      id = "momentum_sma",
      title = "动量选股 + 均线择时",
      tags = List("趋势跟随", "选股", "择时"),
      risk = "中",
      spec = StrategySpec(
        name = "动量选股 + 均线择时",
        selection = Some(SelectionSpec("momentum", Map("lookbackDays" -> 20), topK = 5)),
        timing = Some(TimingSpec("sma_cross", Map("fast" -> 5, "slow" -> 20, "size" -> 100))),
        source = "template",
      ),
    ),
  )

  def templatesJson: String =
    val items = all.map { t =>
      val tags = t.tags.map(x => s""""${x}"""").mkString(",")
      s"""{"id":"${t.id}","title":"${esc(t.title)}","tags":[$tags],"risk":"${t.risk}","spec":${specJson(t.spec)}}"""
    }
    s"""{"templates":[${items.mkString(",")}]}"""

  private def specJson(s: StrategySpec): String =
    val sel = s.selection.map { x =>
      val ps = intMapJson(x.params)
      s"""{"factorId":"${x.factorId}","params":$ps,"topK":${x.topK}}"""
    }.getOrElse("null")
    val tim = s.timing.map { x =>
      val ps = intMapJson(x.params)
      s"""{"strategyId":"${x.strategyId}","params":$ps}"""
    }.getOrElse("null")
    s"""{"name":"${esc(s.name)}","selection":$sel,"timing":$tim,"source":"${esc(s.source)}"}"""

  private def intMapJson(m: Map[String, Int]): String =
    val pairs = m.map { case (k, v) => s""""$k":$v""" }.mkString(",")
    s"{$pairs}"

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")
