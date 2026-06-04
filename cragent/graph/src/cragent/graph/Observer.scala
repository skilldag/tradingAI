package cragent.graph

import cragent.config.AgentConfig
import cragent.message.ChatMessage
import cragent.openai.OpenAIClient
import io.circe.*
import io.circe.parser.*

import scala.concurrent.{ExecutionContext, Future}

enum ObserverDecision:
  case Complete, Continue, Replan

object ObserverDecision:
  def parse(s: String): ObserverDecision = s.toLowerCase match
    case "complete" => Complete
    case "continue" => Continue
    case "replan"   => Replan
    case _          => Complete

final case class TaskRevision(
    id: String,
    action: String,
    title: Option[String] = None,
    description: Option[String] = None,
    dependsOn: Option[List[String]] = None,
)

final case class ObserverResult(
    decision: ObserverDecision,
    reason: String,
    revisions: List[TaskRevision] = Nil,
)

final case class ReplanDiff(added: List[String], removed: List[String], updated: List[String])

final class Observer(
    config: AgentConfig,
    client: OpenAIClient,
    evaluateFn: Option[(String, ExecutionGraph, GraphContext) => ObserverResult] = None,
)(using ec: ExecutionContext):

  def evaluate(goal: String, graph: ExecutionGraph, context: GraphContext): Future[ObserverResult] =
    evaluateFn match
      case Some(fn) => Future.successful(fn(goal, graph, context))
      case None =>
        if allCompleted(graph) then
          Future.successful(ObserverResult(ObserverDecision.Complete, "all tasks completed"))
        else
          val prompt = buildObserverPrompt(goal, graph, context)
          val messages = List(
            ChatMessage(role = "system", content = Observer.DecisionPrompt),
            ChatMessage(role = "user", content = prompt),
          )
          client.chatWithTools(messages, Nil).map(r => parseResponse(r.content))

  private def allCompleted(graph: ExecutionGraph): Boolean =
    graph.allNodes.nonEmpty && graph.allNodes.forall(_.isCompleted)

  private def buildObserverPrompt(goal: String, graph: ExecutionGraph, context: GraphContext): String =
    val sb = new StringBuilder(s"Goal: $goal\n\nGraph state:\n")
    graph.allNodes.foreach { n =>
      val output = context.sharedMemory.get(n.id).map(_.output).getOrElse("")
      val short = if output.length > 200 then output.take(200) + "..." else output
      sb.append(s"- ${n.id} [${n.state.jsonName}]: ${n.title}")
      if short.nonEmpty then sb.append(s" | output: $short")
      sb.append("\n")
    }
    sb.toString

  private def parseResponse(raw: String): ObserverResult =
    val content = JsonExtract.stripFences(raw)
    parse(content) match
      case Left(_) =>
        ObserverResult(ObserverDecision.Replan, "observer parse failed", Nil)
      case Right(json) =>
        val c = json.hcursor
        val decision = ObserverDecision.parse(c.get[String]("decision").getOrElse("replan"))
        val reason = c.get[String]("reason").getOrElse("")
        val revJson = c.downField("revised_tasks").as[List[Json]].getOrElse {
          c.downField("revisions").as[List[Json]].getOrElse(Nil)
        }
        val revisions = revJson.flatMap { rj =>
          val rc = rj.hcursor
          for
            id <- rc.get[String]("id").toOption
            action <- rc.get[String]("action").toOption
          yield TaskRevision(
            id = id,
            action = action,
            title = rc.get[String]("title").toOption,
            description = rc.get[String]("description").toOption,
            dependsOn = rc.get[List[String]]("depends_on").toOption,
          )
        }
        ObserverResult(decision, reason, revisions)

object Observer:
  val DecisionPrompt: String =
    """You are an execution observer for a task DAG. Given the goal, current graph state, and task outputs,
      |decide whether the goal is complete, execution should continue, or the plan needs revision.
      |
      |Return ONLY valid JSON:
      |{
      |  "decision": "complete" | "continue" | "replan",
      |  "reason": "short explanation",
      |  "revised_tasks": [
      |    {
      |      "id": "task-3",
      |      "action": "add" | "update" | "remove",
      |      "title": "optional",
      |      "description": "optional",
      |      "depends_on": ["task-1"]
      |    }
      |  ]
      |}
      |
      |Rules:
      |- decision=complete when the goal is satisfied by completed task outputs
      |- decision=continue when pending tasks remain and no plan change is needed
      |- decision=replan when failed/blocked tasks require revising remaining work
      |- revised_tasks required when decision=replan; only modify pending/failed tasks, never completed ones
      |Data format: JSON""".stripMargin

final class Replanner:
  def apply(graph: ExecutionGraph, revisions: List[TaskRevision]): ReplanDiff =
    val added = scala.collection.mutable.ListBuffer.empty[String]
    val removed = scala.collection.mutable.ListBuffer.empty[String]
    val updated = scala.collection.mutable.ListBuffer.empty[String]

    revisions.foreach { rev =>
      rev.action.toLowerCase match
        case "remove" =>
          removeNode(graph, rev.id)
          removed += rev.id
        case "update" =>
          updateNode(graph, rev)
          updated += rev.id
        case "add" =>
          addNode(graph, rev)
          added += rev.id
        case other =>
          throw new IllegalArgumentException(s"unknown revision action: $other")
    }

    graph.validateAcyclic()
    ReplanDiff(added.toList, removed.toList, updated.toList)

  private def removeNode(graph: ExecutionGraph, nodeId: String): Unit =
    val node = graph.getNode(nodeId)
    if node.isCompleted then throw new IllegalArgumentException(s"cannot remove completed node: $nodeId")
    graph.removeNode(nodeId)

  private def updateNode(graph: ExecutionGraph, rev: TaskRevision): Unit =
    val node = graph.getNode(rev.id)
    if node.isCompleted then throw new IllegalArgumentException(s"cannot update completed node: ${rev.id}")
    val updated = node.copy(
      title = rev.title.getOrElse(node.title),
      description = rev.description.getOrElse(node.description),
      dependencies = rev.dependsOn.getOrElse(node.dependencies),
      state = if node.state == NodeState.Failed then NodeState.Pending else node.state,
      retryCount = 0,
    )
    graph.updateNode(updated)
    rev.dependsOn.foreach(deps => graph.resetIncomingEdges(rev.id, deps))

  private def addNode(graph: ExecutionGraph, rev: TaskRevision): Unit =
    if graph.allNodes.exists(_.id == rev.id) then
      throw new IllegalArgumentException(s"duplicate node id: ${rev.id}")
    val deps = rev.dependsOn.getOrElse(Nil)
    graph.addNode(
      Node(
        id = rev.id,
        title = rev.title.getOrElse(s"Task ${rev.id}"),
        description = rev.description.getOrElse(""),
        dependencies = deps,
        state = NodeState.Pending,
      ),
    )
    if deps.nonEmpty then graph.resetIncomingEdges(rev.id, deps)
