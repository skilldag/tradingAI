package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import crquant.agent.QuantPlanRuntime
import java.nio.file.Path

final class PlanApiHandler(root: Path) extends HttpHandler:

  def handle(ex: HttpExchange): Unit =
    if ex.getRequestMethod != "POST" then
      LocalUiServer.respondJson(ex, 405, """{"error":"method not allowed"}""")
    else
      val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
      val result = UiRequests.decode[UiRequests.PlanApiRequest](body) match
        case Left(msg) => Left(msg)
        case Right(req) =>
          req.action match
            case "create" => QuantPlanRuntime.create(root, req.goal.getOrElse(""))
            case "status" => QuantPlanRuntime.get(req.runId.getOrElse(""))
            case "confirm" => QuantPlanRuntime.confirm(req.runId.getOrElse(""))
            case "cancel"  => QuantPlanRuntime.cancel(req.runId.getOrElse(""))
            case "replan"  => QuantPlanRuntime.replan(req.runId.getOrElse(""))
            case other     => Left(s"未知 action: $other")
      result match
        case Left(msg) =>
          val code = if msg.contains("CR_AGENT") then 503 else 400
          LocalUiServer.respondJson(ex, code, s"""{"error":"${UiJson.esc(msg)}"}""")
        case Right(json) =>
          LocalUiServer.respondJson(ex, 200, s"""{"ok":true,"run":$json}""")
