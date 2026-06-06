package crquant.agent

import cragent.agent.Agent
import cragent.openai.OpenAIClient
import cragent.session.{SessionCompactionRunner, SessionStore, WorkingContext}
import cragent.stream.StreamWriter
import cragent.tool.ToolRegistry
import crquant.actions.QuantActions
import crquant.ui.UiBackend
import java.nio.file.Path

import scala.concurrent.{ExecutionContext, Future}

final class QuantShellAgent(qa: QuantActions, store: SessionStore)(using private val ec: ExecutionContext):

  private val registry = new ToolRegistry()
  CrquantTools.register(registry, qa)

  private val config = CrquantAgentConfig.load(stream = false, defaultMaxSteps = 15)
  private val apiKey: String = config.apiKey

  private val client = new OpenAIClient(config)
  private val agent  = new Agent(config, client, registry)

  def isConfigured: Boolean = apiKey.nonEmpty

  def pendingJsonForStream: String = pendingJson

  def chat(userMessage: String): Future[(String, String, String)] =
    val session      = store.activeSession
    val working      = WorkingContext.build(session, store.currentTree)
    val systemPrompt = s"${QuantShellAgent.SystemPrompt}\n\n${working.contextBlock}"
    agent.runTurn(systemPrompt, userMessage, working.recentMessages, None).map { (reply, turnMessages) =>
      store.appendTurns(turnMessages)
      SessionCompactionRunner.maybeSchedule(store, client, config)
      (reply, pendingJson, store.activeSession.id)
    }

  def chatStream(userMessage: String, writer: StreamWriter): Future[Unit] =
    val streamConfig = CrquantAgentConfig.forStreaming()
    val streamClient = new OpenAIClient(streamConfig)
    val streamAgent  = new Agent(streamConfig, streamClient, registry)
    val session      = store.activeSession
    val working      = WorkingContext.build(session, store.currentTree)
    val systemPrompt = s"${QuantShellAgent.SystemPrompt}\n\n${working.contextBlock}"
    streamAgent.runTurn(systemPrompt, userMessage, working.recentMessages, Some(writer)).map {
      case (_, turnMessages) =>
        store.appendTurns(turnMessages)
        SessionCompactionRunner.maybeSchedule(store, streamClient, streamConfig)
    }

  private def pendingJson: String =
    val items = qa.pendingList.map(p => s"""{"id":"${esc(p.id)}","summary":"${esc(p.summary)}"}""")
    s"""[${items.mkString(",")}]"""

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")

object QuantShellAgent:

  val SystemPrompt: String =
    """你是 crquant A 股量化助手。工作目录为启动 UI 时的仓库根（含 data/、scripts/）。
      |规则：
      |1. 改池、导入数据、选股前必须先调用 crquant_pool_status。
      |2. 写盘只能用 crquant_propose_*；数据覆盖用 crquant_watchlist_coverage（只读检查 Qlib）。
      |3. 不要推荐 pool_status 里 ready=false 的票作为已具备回测数据标的。
      |4. 组合/单票回测可用 crquant_run_portfolio_backtest / crquant_run_single_backtest。
      |5. 策略脚本：先 crquant_script_api（含 starter 入门模板）；改稿前 crquant_read_strategy_script；生成/修改后 crquant_validate_strategy_script。覆盖已有策略用 crquant_propose_strategy_script；新建用户策略（含首版代码）用 crquant_propose_create_strategy。禁止只贴代码不 propose；禁止 StrategySpec JSON 作为最终产物。未注册 API 须诚实说明。
      |用户需在 Web UI 点击「确认」后 pending 才会执行。""".stripMargin

  def apply(root: Path, store: SessionStore)(using ExecutionContext): QuantShellAgent =
    new QuantShellAgent(UiBackend.actions(root), store)
