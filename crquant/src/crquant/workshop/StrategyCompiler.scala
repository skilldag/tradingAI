package crquant.workshop

/** Spec + 池状态 → 三块可编译性 + UC 参数 */
object StrategyCompiler:

  final case class BlockStatus(id: String, label: String, ok: Boolean, message: String)

  final case class Uc2Params(topK: Int, factorId: String, lookbackDays: Int, asOf: String = "")

  final case class Uc3Params(topK: Int, lookbackDays: Int)

  final case class Uc4Params(symbol: String, fast: Int, slow: Int, size: Int)

  final case class CompiledStrategy(
      spec: StrategySpec,
      blocks: List[BlockStatus],
      uc2: Option[Uc2Params],
      uc3: Option[Uc3Params],
      uc4: Option[Uc4Params],
      summary: String
  ):
    def compilable: Boolean = blocks.forall(_.ok)

  // ==================== 核心业务 ====================

  def compile(spec: StrategySpec, pool: PoolSnapshot): CompiledStrategy =
    val selBlock = validateSelection(spec.selection)
    val timBlock = validateTiming(spec.timing)
    val datBlock = validateData(pool)
    val blocks   = List(selBlock, timBlock, datBlock)
    val uc2      = if selBlock.ok then spec.selection.map(toUc2) else None
    val uc3      = if selBlock.ok && datBlock.ok then spec.selection.map(s => Uc3Params(s.topK, s.params.getOrElse("lookbackDays", 20))) else None
    val uc4      = if timBlock.ok then spec.timing.map(toUc4) else None
    CompiledStrategy(spec, blocks, uc2, uc3, uc4, summarize(spec, blocks))

  def compileJson(spec: StrategySpec, pool: PoolSnapshot): String =
    val c = compile(spec, pool)
    val bs = c.blocks.map(b => s"""{"id":"${b.id}","label":"${esc(b.label)}","ok":${b.ok},"message":"${esc(b.message)}"}""").mkString(",")
    val u2 = c.uc2.map(u => s"""{"topK":${u.topK},"factorId":"${u.factorId}","lookbackDays":${u.lookbackDays},"asOf":"${esc(u.asOf)}"}""").getOrElse("null")
    val u3 = c.uc3.map(u => s"""{"topK":${u.topK},"lookbackDays":${u.lookbackDays}}""").getOrElse("null")
    val u4 = c.uc4.map(u => s"""{"symbol":"${esc(u.symbol)}","fast":${u.fast},"slow":${u.slow},"size":${u.size}}""").getOrElse("null")
    s"""{"compilable":${c.compilable},"blocks":[$bs],"uc2":$u2,"uc3":$u3,"uc4":$u4,"summary":"${esc(c.summary)}"}"""

  // ==================== 块校验 ====================

  private def validateSelection(sel: Option[SelectionSpec]): BlockStatus =
    sel match
      case None =>
        BlockStatus("selection", "选股假设", ok = false, message = "未定义选股规则")
      case Some(s) if s.topK < 1 || s.topK > 50 =>
        BlockStatus("selection", "选股假设", ok = false, message = "topK 需在 1–50")
      case Some(s) =>
        EngineRegistry.buildFactor(s.factorId, s.params) match
          case Left(msg)  => BlockStatus("selection", "选股假设", ok = false, message = msg)
          case Right(fac) =>
            BlockStatus("selection", "选股假设", ok = true, message = s"${fac.name} Top${s.topK}")

  private def validateTiming(tim: Option[TimingSpec]): BlockStatus =
    tim match
      case None =>
        BlockStatus("timing", "择时规则", ok = true, message = "未设置（可选）")
      case Some(t) =>
        EngineRegistry.validateTiming(t.strategyId, t.params) match
          case Left(msg) => BlockStatus("timing", "择时规则", ok = false, message = msg)
          case Right(_)  =>
            val p = t.params
            BlockStatus(
              "timing",
              "择时规则",
              ok = true,
              message = s"${t.strategyId} fast=${p.getOrElse("fast", 5)} slow=${p.getOrElse("slow", 20)}",
            )

  private def validateData(pool: PoolSnapshot): BlockStatus =
    if pool.symbols.isEmpty then
      BlockStatus("data", "数据就绪", ok = false, message = "watchlist 为空，先 UC0/UC1 建池")
    else
      val okN = pool.symbols.count(_.ready)
      val need = 2
      if okN >= need && okN == pool.symbols.size then
        BlockStatus("data", "数据就绪", ok = true, message = s"全 ${pool.symbols.size} 只有 qfq")
      else if okN >= need then
        BlockStatus("data", "数据就绪", ok = true, message = s"$okN/${pool.symbols.size} 有 qfq（可选股，建议补全）")
      else
        BlockStatus("data", "数据就绪", ok = false, message = s"仅 $okN 只有 qfq，至少需要 $need 只")

  private def toUc2(s: SelectionSpec): Uc2Params =
    val lookback = s.params.getOrElse("lookbackDays", 20)
    Uc2Params(s.topK, s.factorId, lookback)

  private def toUc4(t: TimingSpec): Uc4Params =
    Uc4Params(
      symbol = "000001",
      fast = t.params.getOrElse("fast", 5),
      slow = t.params.getOrElse("slow", 20),
      size = t.params.getOrElse("size", 100),
    )

  private def summarize(spec: StrategySpec, blocks: List[BlockStatus]): String =
    val head = if spec.name.nonEmpty then spec.name else "未命名策略"
    if blocks.forall(_.ok) then s"$head — 可编译进 UC 流程"
    else
      val bad = blocks.filterNot(_.ok).map(_.label).mkString("、")
      s"$head — 待解决: $bad"

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")
