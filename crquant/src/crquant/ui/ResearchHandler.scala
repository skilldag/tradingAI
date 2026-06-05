package crquant.ui

import com.sun.net.httpserver.HttpExchange
import java.nio.file.Path

/** Research API 路由（/api/research/...） */
final class ResearchHandler(root: Path) extends com.sun.net.httpserver.HttpHandler:

  def handle(ex: HttpExchange): Unit =
    val method = ex.getRequestMethod
    val path   = ex.getRequestURI.getPath.stripSuffix("/")
    val base   = "/api/research"
    if !path.startsWith(base) then
      LocalUiServer.respondJson(ex, 404, """{"ok":false,"error":"not found"}""")
    else
      val sub    = path.stripPrefix(base).stripPrefix("/")
      val query  = Option(ex.getRequestURI.getQuery).flatMap(parseStrategyQuery)
      route(method, sub, query, ex)

  private def parseStrategyQuery(raw: String): Option[String] =
    raw.split("&").toList.collectFirst {
      case s"strategy=$id" => id
      case s if s.startsWith("strategy=") => s.stripPrefix("strategy=")
    }

  private def route(method: String, sub: String, strategyId: Option[String], ex: HttpExchange): Unit =
    sub match
      case "runs" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, ResearchBackend.listJson(root, strategyId))
      case s"runs/$id/curve" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, ResearchBackend.curveJson(root, id))
      case s"runs/$id/trades" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, ResearchBackend.tradesJson(root, id))
      case s"runs/$id" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, ResearchBackend.getJson(root, id))
      case s"runs/$id" if method == "PATCH" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, ResearchBackend.patchNoteJson(root, id, body))
      case s"runs/$id" if method == "DELETE" =>
        LocalUiServer.respondJson(ex, 200, ResearchBackend.deleteJson(root, id))
      case "compare" if method == "POST" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, ResearchBackend.compareJson(root, body))
      case _ =>
        LocalUiServer.respondJson(ex, 405, """{"ok":false,"error":"method not allowed"}""")
