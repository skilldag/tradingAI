package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import io.circe.parser.*

final class AgentSessionHandler extends HttpHandler:

  def handle(ex: HttpExchange): Unit =
    val path = ex.getRequestURI.getPath
    path match
      case "/api/agent/session" =>
        if ex.getRequestMethod != "GET" then methodNotAllowed(ex)
        else LocalUiServer.respondJson(ex, 200, AgentSessionJson.sessionJson(AgentSessionHolder.store))
      case "/api/agent/session/new" =>
        if ex.getRequestMethod != "POST" then methodNotAllowed(ex)
        else
          LocalUiServer.respondJson(ex, 200, AgentSessionJson.newSessionJson(AgentSessionHolder.store))
      case "/api/agent/session/merge" =>
        if ex.getRequestMethod != "POST" then methodNotAllowed(ex)
        else handleMerge(ex)
      case "/api/agent/session/activate" =>
        if ex.getRequestMethod != "POST" then methodNotAllowed(ex)
        else handleActivate(ex)
      case _ =>
        LocalUiServer.respondJson(ex, 404, """{"error":"not found"}""")

  private def handleMerge(ex: HttpExchange): Unit =
    val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
    val ids  = parse(body).flatMap(_.hcursor.get[List[String]]("sourceSessionIds")).getOrElse(Nil)
    if ids.isEmpty then
      LocalUiServer.respondJson(ex, 400, """{"error":"sourceSessionIds required"}""")
    else
      LocalUiServer.respondJson(ex, 200, AgentSessionJson.mergeJson(AgentSessionHolder.store, ids))

  private def handleActivate(ex: HttpExchange): Unit =
    val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
    val id   = parse(body).flatMap(_.hcursor.get[String]("sessionId")).getOrElse("")
    if id.isBlank then
      LocalUiServer.respondJson(ex, 400, """{"ok":false,"error":"sessionId required"}""")
    else
      LocalUiServer.respondJson(ex, 200, ResearchBackend.activateSessionJson(id))

  private def methodNotAllowed(ex: HttpExchange): Unit =
    LocalUiServer.respondJson(ex, 405, """{"error":"method not allowed"}""")
