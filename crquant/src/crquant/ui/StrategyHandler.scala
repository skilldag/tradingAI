package crquant.ui

import com.sun.net.httpserver.HttpExchange
import java.nio.file.Path

/** Strategy catalog API（/api/strategies/...） */
final class StrategyHandler(root: Path) extends com.sun.net.httpserver.HttpHandler:

  def handle(ex: HttpExchange): Unit =
    val method = ex.getRequestMethod
    val path   = ex.getRequestURI.getPath.stripSuffix("/")
    val base   = "/api/strategies"
    if !path.startsWith(base) then
      LocalUiServer.respondJson(ex, 404, """{"ok":false,"error":"not found"}""")
    else
      val sub = path.stripPrefix(base).stripPrefix("/")
      route(method, sub, ex)

  private def parseRunIdQuery(raw: String): Option[String] =
    raw.split("&").toList.collectFirst {
      case s"runId=$id" => id
      case s if s.startsWith("runId=") => s.stripPrefix("runId=")
    }

  private def route(method: String, sub: String, ex: HttpExchange): Unit =
    sub match
      case "" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.listJson(root))
      case "" if method == "POST" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.createJson(root, body))
      case "sdk-api" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.scriptApiJson)
      case s"$id/plots" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.plotsListJson(root, id))
      case s"$id/plots/$file" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.plotGetJson(root, id, file))
      case s"$id/runs" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.runsJson(root, id))
      case s"$id/source/reset" if method == "POST" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.sourceResetJson(root, id))
      case s"$id/source" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.sourceGetJson(root, id))
      case s"$id/source" if method == "PUT" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.sourcePutJson(root, id, body))
      case s"$id/run" if method == "POST" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.runJson(root, id, body))
      case s"$id/versions/publish" if method == "POST" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.versionPublishJson(root, id, body))
      case s"$id/versions/$tail" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.versionGetJson(root, id, tail))
      case s"$id/versions/$tail" if method == "DELETE" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.versionDeleteJson(root, id, tail))
      case s"$id/versions" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.versionsJson(root, id))
      case s"$id/insight/context" if method == "GET" =>
        val runId = Option(ex.getRequestURI.getQuery).flatMap(parseRunIdQuery)
        LocalUiServer.respondJson(ex, 200, StrategyBackend.insightContextJson(root, id, runId))
      case s"$id/insight/brief" if method == "PUT" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.insightBriefPutJson(root, id, body))
      case s"$id/insight/version" if method == "PUT" =>
        val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
        LocalUiServer.respondJson(ex, 200, StrategyBackend.insightVersionPutJson(root, id, body))
      case s"$id/insight" if method == "GET" =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.insightJson(root, id))
      case id if method == "GET" && id.nonEmpty && !id.contains("/") =>
        LocalUiServer.respondJson(ex, 200, StrategyBackend.getJson(root, id))
      case _ =>
        LocalUiServer.respondJson(ex, 405, """{"ok":false,"error":"method not allowed"}""")
