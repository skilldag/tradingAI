package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import crquant.agent.QuantShellAgent
import java.nio.file.Path
import scala.concurrent.Await
import scala.concurrent.duration.Duration
import scala.concurrent.ExecutionContext.Implicits.global

final class AgentChatHandler(root: Path) extends HttpHandler:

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
            LocalUiServer.respondJson(
              ex,
              503,
              """{"error":"未配置 CR_AGENT_API_KEY（或 .env）"}""",
            )
          else
            try
              val (reply, pendingArr, sessionId) =
                Await.result(agent.chat(msg), Duration(300, "seconds"))
              val json =
                s"""{"reply":"${UiJson.esc(reply)}","pending":$pendingArr,"sessionId":"${UiJson.esc(sessionId)}"}"""
              LocalUiServer.respondJson(ex, 200, json)
            catch
              case e: Exception =>
                LocalUiServer.respondJson(ex, 500, s"""{"error":"${UiJson.esc(e.getMessage)}"}""")
