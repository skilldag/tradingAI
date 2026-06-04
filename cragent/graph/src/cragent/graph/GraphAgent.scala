package cragent.graph

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.openai.OpenAIClient
import cragent.stream.StreamWriter
import cragent.tool.ToolRegistry
import io.circe.Json

import scala.concurrent.{ExecutionContext, Future}

final class GraphAgent(
    config: AgentConfig,
    client: OpenAIClient,
    registry: ToolRegistry,
    observer: Option[Observer] = None,
)(using ec: ExecutionContext):

  def runGoal(goal: String): Future[String] =
    planOnly(goal).flatMap { case (plan, graph) =>
      if plan.tasks.isEmpty then fallbackDirect(goal)
      else
        executeConfirmed(graph, plan).map { case (result, _) =>
          summarizeResult(plan, result)
        }
    }

  def planOnly(
      goal: String,
      writer: Option[StreamWriter] = None,
  ): Future[(TaskPlan, ExecutionGraph)] =
    val planner = new PlanBuilder(config, client)
    planner.plan(goal, writer).map { plan =>
      if plan.tasks.isEmpty then (plan, new ExecutionGraph())
      else
        val graph = planner.buildGraph(plan)
        graph.planningState = PlanningState.PlanValidation
        (plan, graph)
    }

  def executeConfirmed(
      graph: ExecutionGraph,
      plan: TaskPlan,
      handler: Option[NodeHandler] = None,
      onEvent: Option[(String, String, Map[String, Json]) => Unit] = None,
  ): Future[(GraphRunResult, GraphContext)] =
    Future {
      val executor = new GraphExecutor()
      val nodeHandler = handler.getOrElse(new LlmNodeHandler(config, client, registry))
      executor.registerHandler(NodeType.Task, nodeHandler)
      executor.onEvent = onEvent
      val context = GraphContext(graph = graph, registry = Some(registry))
      graph.planningState = PlanningState.Execution
      val result = executor.execute(graph, context)
      if !result.haltedForAdjustment then
        graph.planningState =
          if result.success then PlanningState.Completed else PlanningState.Observing
      (result, context)
    }

  def observe(
      goal: String,
      graph: ExecutionGraph,
      context: GraphContext,
  ): Future[ObserverResult] =
    graph.planningState = PlanningState.Observing
    val obs = observer.getOrElse(new Observer(config, client))
    obs.evaluate(goal, graph, context)

  def applyReplan(graph: ExecutionGraph, revisions: List[TaskRevision]): ReplanDiff =
    val diff = new Replanner().apply(graph, revisions)
    graph.planningState = PlanningState.PlanValidation
    diff

  def syncPlanTasks(plan: TaskPlan, graph: ExecutionGraph): TaskPlan =
    val tasks = graph.allNodes.map { n =>
      PlannedTask(
        id = n.id,
        title = n.title,
        description = n.description,
        dependsOn = n.dependencies,
        priority = n.priority,
        toolNames = n.toolBinding.toolNames,
      )
    }
    TaskPlan(plan.goal, tasks)

  def summarizeResult(plan: TaskPlan, result: GraphRunResult): String =
    val sb = new StringBuilder(s"## Plan: ${plan.goal}\n\n")
    if result.success then sb.append(s"All ${result.total} tasks completed successfully.\n\n")
    else
      sb.append(s"${result.completed}/${result.total} tasks completed, ${result.failed} failed.\n\n")
    sb.append("### Summary\n")
    sb.append(s"- Total tasks: ${result.total}\n")
    sb.append(s"- Completed: ${result.completed}\n")
    sb.append(s"- Failed: ${result.failed}\n")
    sb.append(s"- Skipped: ${result.skipped}\n")
    sb.append(f"- Completion rate: ${result.completionRate}%.2f\n")
    if result.failedNodes.nonEmpty then
      sb.append("\n### Failed Tasks\n")
      result.failedNodes.foreach { nid =>
        val title = plan.tasks.find(_.id == nid).map(_.title).getOrElse("unknown")
        sb.append(s"- $nid: $title\n")
      }
    sb.toString

  private def fallbackDirect(goal: String): Future[String] =
    val agent = new Agent(config, client, registry)
    agent.run("Complete the following goal:", goal)
