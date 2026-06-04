package cragent.graph

import io.circe.*
import io.circe.parser.*

object JsonExtract:
  def stripFences(raw: String): String =
    val fence = """```(?:json)?\s*\n(.+?)\n```""".r
    fence.findFirstMatchIn(raw).map(_.group(1)).getOrElse(raw)

final case class PlannedTask(
    id: String,
    title: String,
    description: String,
    priority: Int = 1,
    dependsOn: List[String] = Nil,
    toolNames: List[String] = Nil,
)

final case class TaskPlan(goal: String, tasks: List[PlannedTask])

object TaskPlan:
  def parse(raw: String): TaskPlan =
    val content = JsonExtract.stripFences(raw)
    io.circe.parser.parse(content) match
      case Left(_) =>
        val short = if raw.length > 80 then raw.take(80) + "..." else raw
        TaskPlan(short, Nil)
      case Right(json) =>
        val cursor = json.hcursor
        val goal = cursor.get[String]("goal").getOrElse {
          if raw.length > 80 then raw.take(80) + "..." else raw
        }
        val tasks = cursor.downField("tasks").as[List[Json]].getOrElse(Nil).zipWithIndex.map {
          case (tj, i) =>
            val c = tj.hcursor
            PlannedTask(
              id = c.get[String]("id").getOrElse(s"task-${i + 1}"),
              title = c.get[String]("title").getOrElse(s"Task ${i + 1}"),
              description = c.get[String]("description").getOrElse(""),
              priority = c.get[Int]("priority").getOrElse(1),
              dependsOn = c.get[List[String]]("depends_on").getOrElse(Nil),
              toolNames = c.get[List[String]]("tool_names").getOrElse(Nil),
            )
        }
        TaskPlan(goal, tasks)
