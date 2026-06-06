package crquant.script

/** Script API 文档 — 供 Agent / UI */
object ScriptApiRegistry:

  def apiJson: String =
    val examples = List("momentum_top10", "momentum_sma").flatMap(StrategySourceStore.builtin)
    val exBlock  = examples.headOption.getOrElse("")
    s"""{
      |"factors":[{"id":"momentum","params":["lookback"]}],
      |"ctxFields":["pool","top_k","lookback","rebalance"],
      |"ctxMethods":["rank","is_rebalance_day","rebalance_equal_weight"],
      |"lifecycle":["initialize","before_trading","handle_data"],
      |"forbidden":["import","exec","open","自定义 def"],
      |"example":${jsonStr(exBlock)}
      |}""".stripMargin

  private def jsonStr(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
