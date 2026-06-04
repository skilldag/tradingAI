package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import crquant.agent.QuantPlanRuntime
import java.nio.file.Path

final class PlanApiHandler(root: Path) extends HttpHandler:

  def handle(ex: HttpExchange): Unit =
    if ex.getRequestMethod != "POST" then
      LocalUiServer.respondJson(ex, 405, """{"error":"method not allowed"}""")
    else
      val body   = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
      val action = UiJson.field(body, "action").getOrElse("")
      val result = action match
        case "create" =>
          val goal = UiJson.field(body, "goal").getOrElse("")
          QuantPlanRuntime.create(root, goal)
        case "status" =>
          val id = UiJson.field(body, "runId").getOrElse("")
          QuantPlanRuntime.get(id)
        case "confirm" => QuantPlanRuntime.confirm(UiJson.field(body, "runId").getOrElse(""))
        case "cancel"  => QuantPlanRuntime.cancel(UiJson.field(body, "runId").getOrElse(""))
        case "replan"  => QuantPlanRuntime.replan(UiJson.field(body, "runId").getOrElse(""))
        case other     => Left(s"未知 action: $other")
      result match
        case Left(msg) =>
          val code = if msg.contains("CR_AGENT") then 503 else 400
          LocalUiServer.respondJson(ex, code, s"""{"error":"${UiJson.esc(msg)}"}""")
        case Right(json) =>
          LocalUiServer.respondJson(ex, 200, s"""{"ok":true,"run":$json}""")
