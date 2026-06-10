package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import crquant.agent.QuantShellAgent
import java.nio.file.Path
import scala.concurrent.Await
import scala.concurrent.duration.Duration
import scala.concurrent.ExecutionContext.Implicits.global

final class AgentChatStreamHandler(root: Path) extends HttpHandler:

  def handle(ex: HttpExchange): Unit =
    if ex.getRequestMethod != "POST" then
      LocalUiServer.respondJson(ex, 405, """{"error":"method not allowed"}""")
    else
      val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
      UiRequests.decode[UiRequests.AgentChatRequest](body) match
        case Left(msg) =>
          LocalUiServer.respondJson(ex, 400, s"""{"error":"${UiJson.esc(msg)}"}""")
        case Right(req) if req.message.trim.isEmpty =>
          LocalUiServer.respondJson(ex, 400, """{"error":"empty message"}""")
        case Right(req) =>
          val msg   = req.message.trim
          val store = AgentSessionHolder.store
          req.scopeKey.filter(_.nonEmpty).foreach(store.activateScope)
          val agent = QuantShellAgent(root, store)
          if !agent.isConfigured then
            LocalUiServer.respondJson(ex, 503, """{"error":"未配置 CR_AGENT_API_KEY（或 .env）"}""")
          else
            val sessionId = store.activeSession.id
            val writer    = JdkSseStreamWriter.open(ex, sessionId, () => agent.pendingJsonForStream)
            try
              Await.result(agent.chatStream(msg, writer), Duration(300, "seconds"))
            catch
              case e: Exception =>
                writer.error(e.getMessage)
            finally
              writer.closeSafely()
