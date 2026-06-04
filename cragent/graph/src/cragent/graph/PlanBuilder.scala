package cragent.graph

import cragent.agent.StreamingToolLoop
import cragent.config.AgentConfig
import cragent.message.ChatMessage
import cragent.openai.{ChatStream, OpenAIClient}
import cragent.stream.StreamWriter
import cragent.tool.ToolDefinition

import scala.concurrent.{ExecutionContext, Future}

final class PlanBuilder(config: AgentConfig, client: OpenAIClient)(using ec: ExecutionContext):

  def plan(
      goal: String,
      writer: Option[StreamWriter] = None,
      streamFactory: Option[(List[ChatMessage], List[ToolDefinition]) => Future[ChatStream]] = None,
  ): Future[TaskPlan] =
    val useStream = writer.isDefined && config.stream
    val systemPrompt =
      if useStream then s"${PlanBuilder.PlanPrompt}\n\n${StreamingToolLoop.ThinkingPromptSuffix}"
      else PlanBuilder.PlanPrompt
    val messages = List(
      ChatMessage(role = "system", content = systemPrompt),
      ChatMessage(role = "user", content = s"Goal: $goal"),
    )
    if useStream then
      val w = writer.get
      val factory = streamFactory.getOrElse(client.chatStreamWithTools(_, _))
      factory(messages, Nil).flatMap { stream =>
        StreamingToolLoop.consumeStream(stream, w, toolRound = 0).map { resp =>
          w.completePlan(resp.content)
          TaskPlan.parse(resp.content)
        }
      }
    else client.chatWithTools(messages, Nil).map(r => TaskPlan.parse(r.content))

  def buildGraph(plan: TaskPlan): ExecutionGraph =
    val graph = new ExecutionGraph()
    plan.tasks.foreach { pt =>
      graph.addNode(
        Node(
          id = pt.id,
          title = pt.title,
          description = pt.description,
          nodeType = NodeType.Task,
          state = NodeState.Pending,
          dependencies = pt.dependsOn,
          priority = pt.priority,
          toolBinding = ToolBinding(toolNames = pt.toolNames),
        ),
      )
    }
    val deps = plan.tasks.filter(_.dependsOn.nonEmpty).map(pt => pt.id -> pt.dependsOn).toMap
    if deps.nonEmpty then graph.addDependencies(deps)
    graph.planningState = PlanningState.PlanGeneration
    graph

object PlanBuilder:
  val PlanPrompt: String =
    """You are a task planning system. Given a user's goal, decompose it into a
      |DAG of concrete, sequential tasks that accomplish the goal.
      |
      |Return ONLY valid JSON with this exact structure — no markdown, no commentary:
      |{
      |  "goal": "one-line goal summary",
      |  "tasks": [
      |    {
      |      "id": "task-1",
      |      "title": "short title",
      |      "description": "what this task does",
      |      "priority": 1,
      |      "depends_on": [],
      |      "tool_names": []
      |    }
      |  ]
      |}
      |
      |Rules:
      |- task IDs: "task-1", "task-2", etc.
      |- depends_on references other task IDs by exact match
      |- priority: 1=normal, 2=high, 3=critical
      |- If a task needs a tool, list it in tool_names
      |- Break the goal into independent parallel work where possible
      |Data format: JSON""".stripMargin
