package crquant.agent

import cragent.message.ExecutionResult
import cragent.tool.*
import crquant.actions.{PendingKind, QuantActions}
import io.circe.Json
import java.nio.file.Path

// ==================== Tool 注册 ====================

object CrquantTools:

  def register(registry: ToolRegistry, qa: QuantActions): Unit =
    register(registry, qa, qa.root)

  def register(registry: ToolRegistry, qa: QuantActions, root: Path): Unit =
    registry.register(new PoolStatusTool(qa))
    registry.register(new ProposeWatchlistTool(qa))
    registry.register(new ProposeInitPoolTool(qa))
    registry.register(new WatchlistCoverageTool(qa))
    registry.register(new ProposeScanTool(qa))
    registry.register(new RunPortfolioBacktestTool(qa))
    registry.register(new RunSingleBacktestTool(qa))
    WorkshopTools.register(registry, root)
    ScriptTools.register(registry, qa, root)

// ==================== 只读 ====================

private final class PoolStatusTool(qa: QuantActions) extends Tool:
  def name        = "crquant_pool_status"
  def description = "Read watchlist symbols and whether Qlib bin has data for each."
  def parameters  = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    ExecutionResult(success = true, output = qa.poolStatusJson)

// ==================== propose（写盘需 UI 确认） ====================

private final class ProposeWatchlistTool(qa: QuantActions) extends Tool:
  def name        = "crquant_propose_watchlist"
  def description = "Propose new watchlist content; user must confirm in UI before write."
  def parameters  = ToolParameters(
    properties = Map(
      "lines" -> ToolParameterProperty("string", "Watchlist body, one symbol per line"),
    ),
    required = List("lines"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val lines = args.get("lines").flatMap(_.asString).getOrElse("")
    val p     = qa.propose(PendingKind.SaveWatchlist, Map("lines" -> lines), "写入 watchlist")
    ExecutionResult(success = true, output = s"PENDING:${p.id} ${p.summary}")

private final class ProposeInitPoolTool(qa: QuantActions) extends Tool:
  def name        = "crquant_propose_init_pool"
  def description = "Propose copying template watchlist to data/universe/watchlist.txt."
  def parameters  = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    val p = qa.propose(PendingKind.InitPool, Map.empty, "初始化股票池")
    ExecutionResult(success = true, output = s"PENDING:${p.id} ${p.summary}")

private final class WatchlistCoverageTool(qa: QuantActions) extends Tool:
  def name        = "crquant_watchlist_coverage"
  def description = "Check watchlist symbols against local Qlib bin (no import needed)."
  def parameters  = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    val r = QuantActions.watchlistCoverageJson(qa.root)
    ExecutionResult(success = r.ok, output = r.output)

private final class ProposeScanTool(qa: QuantActions) extends Tool:
  def name        = "crquant_propose_scan"
  def description = "Propose cross-section momentum scan; writes selection CSV after confirm."
  def parameters  = ToolParameters(
    properties = Map(
      "topK" -> ToolParameterProperty("string", "Top K symbols"),
      "asOf" -> ToolParameterProperty("string", "YYYYMMDD optional"),
      "pool" -> ToolParameterProperty("string", "watchlist or csi300/csi500/csi1000"),
    ),
    required = List("topK"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val topK = args.get("topK").flatMap(_.asString).getOrElse("5")
    val asOf = args.get("asOf").flatMap(_.asString).getOrElse("")
    val pool = args.get("pool").flatMap(_.asString).getOrElse("watchlist")
    val p    = qa.propose(
      PendingKind.Scan,
      Map("topK" -> topK, "asOf" -> asOf, "pool" -> pool),
      s"选股 Top$topK ($pool)"
    )
    ExecutionResult(success = true, output = s"PENDING:${p.id} ${p.summary}")

// ==================== 即时（stdout） ====================

private final class RunPortfolioBacktestTool(qa: QuantActions) extends Tool:
  def name        = "crquant_run_portfolio_backtest"
  def description = "Run portfolio backtest for TopK (stdout only)."
  def parameters  = ToolParameters(
    properties = Map(
      "topK" -> ToolParameterProperty("string", "Top K"),
      "pool" -> ToolParameterProperty("string", "watchlist or csi300/csi500/csi1000"),
    ),
    required = List("topK"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val topK = args.get("topK").flatMap(_.asString).flatMap(_.toIntOption).getOrElse(5)
    val pool = args.get("pool").flatMap(_.asString).getOrElse("watchlist")
    val r    = qa.runImmediate("backtest", topK, "000001", "", pool)
    if r.ok then ExecutionResult(success = true, output = r.output)
    else ExecutionResult(success = false, error = Some(r.output))

private final class RunSingleBacktestTool(qa: QuantActions) extends Tool:
  def name        = "crquant_run_single_backtest"
  def description = "Run single-stock SMA backtest (stdout only)."
  def parameters  = ToolParameters(
    properties = Map("symbol" -> ToolParameterProperty("string", "Symbol")),
    required = List("symbol"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val sym = args.get("symbol").flatMap(_.asString).getOrElse("000001")
    val r   = qa.runImmediate("mybacktest", 5, sym, "")
    if r.ok then ExecutionResult(success = true, output = r.output)
    else ExecutionResult(success = false, error = Some(r.output))
