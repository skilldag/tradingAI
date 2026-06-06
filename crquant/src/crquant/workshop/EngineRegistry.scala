package crquant.workshop

import crquant.selection.{Factor, MomentumFactor}

/** 引擎能力注册表 — Agent 与 StrategyCompiler 的单一事实来源 */
object EngineRegistry:

  // ==================== 元数据模型 ====================

  final case class ParamSchema(
      name: String,
      typ: String,
      defaultValue: Int,
      min: Int,
      max: Int,
      description: String
  )

  final case class FactorCapability(
      id: String,
      displayName: String,
      description: String,
      params: List[ParamSchema],
      aliases: List[String] = Nil
  )

  final case class TimingCapability(
      id: String,
      displayName: String,
      description: String,
      params: List[ParamSchema],
      aliases: List[String] = Nil
  )

  final case class ActionCapability(id: String, description: String)

  final case class Capabilities(
      factors: List[FactorCapability],
      timing: List[TimingCapability],
      actions: List[ActionCapability],
      dataRequirements: List[String]
  )

  // ==================== 注册内容（与代码实现同步） ====================

  private val returnParams = List(
    ParamSchema("lookbackDays", "int", 20, 5, 252, "收益率回看交易日")
  )

  private val momentumParams = List(
    ParamSchema("lookbackDays", "int", 20, 5, 252, "动量回看交易日")
  )

  private val smaParams = List(
    ParamSchema("fast", "int", 5, 2, 120, "快均线周期"),
    ParamSchema("slow", "int", 20, 3, 250, "慢均线周期"),
    ParamSchema("size", "int", 100, 100, 10000, "每笔股数（100 整数倍）")
  )

  val capabilities: Capabilities = Capabilities(
    factors = List(
      FactorCapability(
        id = "momentum",
        displayName = "价格动量",
        description = "回看 N 日收益率横截面排名",
        params = momentumParams,
        aliases = List("动量", "momentum20"),
      ),
      FactorCapability(
        id = "return",
        displayName = "N 日收益率",
        description = "close 的 N 日 return，横截面排名（与 momentum 同公式）",
        params = returnParams,
        aliases = List("ret", "收益率"),
      ),
    ),
    timing = List(
      TimingCapability(
        id = "sma_cross",
        displayName = "双均线交叉",
        description = "快线上穿慢线买入，下穿卖出",
        params = smaParams,
        aliases = List("均线", "SMA", "sma"),
      )
    ),
    actions = List(
      ActionCapability("scan", "横截面选股 TopK → selection CSV（pending）"),
      ActionCapability("portfolio_backtest", "组合等权回测（stdout）"),
      ActionCapability("single_backtest", "单票 SMA 回测（stdout）"),
    ),
    dataRequirements = List("QLIB_DATA_ROOT / ~/Downloads/qlib_bin", "data/universe/watchlist.txt"),
  )

  def factors: List[FactorCapability]     = capabilities.factors
  def timingStrategies: List[TimingCapability] = capabilities.timing

  // ==================== 构建运行时对象 ====================

  def buildFactor(factorId: String, params: Map[String, Int]): Either[String, Factor] =
    normalizeId(factorId, factors.map(f => f.id -> f.aliases).toMap) match
      case Left(msg)  => Left(msg)
      case Right("momentum") =>
        val lookback = paramInt(params, "lookbackDays", momentumParams.head)
        if lookback < 5 || lookback > 252 then Left("momentum lookbackDays 需在 5–252")
        else Right(MomentumFactor(lookback, "momentum"))
      case Right("return") =>
        val lookback = paramInt(params, "lookbackDays", returnParams.head)
        if lookback < 5 || lookback > 252 then Left("return lookbackDays 需在 5–252")
        else Right(MomentumFactor(lookback, "return"))
      case Right(other) => Left(s"未实现的因子: $other")

  def validateTiming(strategyId: String, params: Map[String, Int]): Either[String, Unit] =
    normalizeId(strategyId, timingStrategies.map(t => t.id -> t.aliases).toMap) match
      case Left(msg) => Left(msg)
      case Right("sma_cross") =>
        val fast = paramInt(params, "fast", smaParams(0))
        val slow = paramInt(params, "slow", smaParams(1))
        val size = paramInt(params, "size", smaParams(2))
        if fast >= slow then Left("sma_cross: fast 必须 < slow")
        else if size < 100 || size % 100 != 0 then Left("sma_cross: size 须为 >=100 的 100 整数倍")
        else Right(())
      case Right(other) => Left(s"未实现的择时: $other")

  // ==================== JSON（供 Agent / UI） ====================

  def capabilitiesJson: String =
    val fs = factors.map(f => factorJson(f)).mkString(",")
    val ts = timingStrategies.map(t => timingJson(t)).mkString(",")
    val as = capabilities.actions.map(a => s"""{"id":"${a.id}","description":"${esc(a.description)}"}""").mkString(",")
    val dr = capabilities.dataRequirements.map(d => s""""${esc(d)}"""").mkString(",")
    s"""{"factors":[$fs],"timing":[$ts],"actions":[$as],"dataRequirements":[$dr]}"""

  // ==================== 工具方法 ====================

  private def factorJson(f: FactorCapability): String =
    val ps = f.params.map(paramJson).mkString(",")
    val al = f.aliases.map(a => s""""${esc(a)}"""").mkString(",")
    s"""{"id":"${f.id}","displayName":"${esc(f.displayName)}","description":"${esc(f.description)}","params":[$ps],"aliases":[$al]}"""

  private def timingJson(t: TimingCapability): String =
    val ps = t.params.map(paramJson).mkString(",")
    val al = t.aliases.map(a => s""""${esc(a)}"""").mkString(",")
    s"""{"id":"${t.id}","displayName":"${esc(t.displayName)}","description":"${esc(t.description)}","params":[$ps],"aliases":[$al]}"""

  private def paramJson(p: ParamSchema): String =
    s"""{"name":"${p.name}","type":"${p.typ}","default":${p.defaultValue},"min":${p.min},"max":${p.max},"description":"${esc(p.description)}"}"""

  private def paramInt(params: Map[String, Int], name: String, schema: ParamSchema): Int =
    params.getOrElse(name, schema.defaultValue)

  private def normalizeId(raw: String, registry: Map[String, List[String]]): Either[String, String] =
    val key = raw.trim.toLowerCase.replace('-', '_')
    registry.collectFirst {
      case (id, aliases) if id == key || aliases.map(_.toLowerCase).contains(key) => id
    }.toRight(s"未注册的因子/择时: $raw；请调用 capabilities 查看可用 id")

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")
