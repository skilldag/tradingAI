package cragent.run

import cragent.graph.*
import io.circe.*
import io.circe.syntax.*

import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.*

final class RunService(
    store: RunStore,
    events: EventBus,
    graphAgent: GraphAgent,
    planProvider: Option[String => (TaskPlan, ExecutionGraph)] = None,
    handlerFactory: Option[() => NodeHandler] = None,
)(using ec: ExecutionContext):

  def create(goal: String): RunModel =
    val id = s"run_${System.currentTimeMillis()}"
    val run = new RunModel(id = id, goal = goal, state = RunState.Created)
    store.save(run)
    Future(spawnLifecycle(run))
    run

  def get(id: String): RunModel = store.get(id)

  def updatePlan(id: String, patches: List[NodePatch]): RunModel =
    val run = store.get(id)
    if run.state != RunState.AwaitingConfirm then
      throw new IllegalArgumentException(s"cannot update plan in state ${run.state}")
    val graph = run.graph.getOrElse(throw new IllegalArgumentException("run has no graph"))
    GraphSerializer.applyPatches(graph, patches)
    run.touch()
    store.save(run)
    run

  def confirm(id: String): RunModel =
    val run = store.get(id)
    if run.state != RunState.AwaitingConfirm then
      throw new IllegalArgumentException(s"cannot confirm in state ${run.state}")
    run.signalConfirm(ConfirmAction.Confirm)
    run

  def cancel(id: String): RunModel =
    val run = store.get(id)
    if run.state == RunState.AwaitingConfirm then run.signalConfirm(ConfirmAction.Cancel)
    else
      run.state = RunState.Cancelled
      run.touch()
      store.save(run)
    run

  def replan(id: String): RunModel =
    val run = store.get(id)
    if run.state != RunState.AwaitingConfirm then
      throw new IllegalArgumentException(s"cannot replan in state ${run.state}")
    run.signalConfirm(ConfirmAction.Replan)
    run

  def retryNode(id: String, nodeId: String): RunModel =
    val run = store.get(id)
    val graph = run.graph.getOrElse(throw new IllegalArgumentException("run has no graph"))
    val node = graph.getNode(nodeId)
    if node.state != NodeState.Failed then
      throw new IllegalArgumentException(s"node $nodeId is not failed")
    graph.updateNode(node.transitionTo(NodeState.Pending))
    run.state = RunState.Executing
    run.touch()
    store.save(run)
    Future(executeRun(run))
    run

  private def spawnLifecycle(run: RunModel): Unit =
    try runLifecycle(run)
    catch
      case ex: Exception =>
        run.state = RunState.Error
        run.error = Some(ex.getMessage)
        run.touch()
        store.save(run)
        events.emit("run.error", run.id, Map("error" -> Json.fromString(ex.getMessage)))

  private def runLifecycle(run: RunModel): Unit =
    var continuePlanning = true
    while continuePlanning do
      run.state = RunState.Planning
      run.touch()
      store.save(run)

      val (plan, graph) = planFor(run)
      if plan.tasks.isEmpty then
        run.state = RunState.Error
        run.error = Some("empty plan")
        run.touch()
        store.save(run)
        events.emit("run.error", run.id, Map("error" -> Json.fromString("empty plan")))
        return

      run.plan = Some(plan)
      run.graph = Some(graph)
      run.state = RunState.AwaitingConfirm
      run.touch()
      store.save(run)
      events.emit("run.planned", run.id, Map("graph" -> GraphSerializer.graphToJson(graph)))

      run.awaitConfirm() match
        case ConfirmAction.Confirm =>
          continuePlanning = false
          executeRun(run)
        case ConfirmAction.Cancel =>
          run.state = RunState.Cancelled
          run.touch()
          store.save(run)
          return
        case ConfirmAction.Replan =>
          run.state = RunState.Replanning
          run.touch()
          store.save(run)

  private def executeRun(run: RunModel): Unit =
    (run.plan, run.graph) match
      case (None, _) | (_, None) => ()
      case (Some(initialPlan), Some(initialGraph)) =>
        executeRunLoop(run, initialPlan, initialGraph)

  private def executeRunLoop(run: RunModel, initialPlan: TaskPlan, initialGraph: ExecutionGraph): Unit =
    var plan = initialPlan
    var graph = initialGraph
    var replanCount = 0
    val maxReplan = ReplanConfig.maxCount
    var lastResult: GraphRunResult = GraphRunResult(
      success = false,
      total = 0,
      completed = 0,
      failed = 0,
      skipped = 0,
      completionRate = 0.0,
      failedNodes = Nil,
    )
    var lastCompleted = 0
    var done = false

    while !done do
      run.state = RunState.Executing
      run.touch()
      store.save(run)

      val handler = handlerFactory.map(_())
      val (result, context) = Await.result(
        graphAgent.executeConfirmed(
          graph,
          plan,
          handler = handler,
          onEvent = Some((eventType, nodeId, payload) =>
            handleNodeEvent(run, eventType, nodeId, payload),
          ),
        ),
        Duration.Inf,
      )
      lastResult = result
      graph = run.graph.getOrElse(graph)
      plan = run.plan.getOrElse(plan)

      events.emit("run.observing", run.id, Map("halted" -> Json.fromBoolean(result.haltedForAdjustment)))

      val observation = Await.result(graphAgent.observe(run.goal, graph, context), Duration.Inf)
      run.observerReason = Some(observation.reason)
      run.touch()
      store.save(run)

      observation.decision match
        case ObserverDecision.Complete =>
          done = true
        case ObserverDecision.Continue =>
          if result.completed == lastCompleted then done = true
          else lastCompleted = result.completed
        case ObserverDecision.Replan =>
          replanCount += 1
          if replanCount > maxReplan then
            run.state = RunState.Error
            run.error = Some(s"max replan count exceeded ($maxReplan)")
            run.touch()
            store.save(run)
            events.emit("run.error", run.id, Map("error" -> Json.fromString(run.error.get)))
            return

          val diff = graphAgent.applyReplan(graph, observation.revisions)
          plan = graphAgent.syncPlanTasks(plan, graph)
          run.plan = Some(plan)
          run.graph = Some(graph)
          run.replanDiff = Some(replanDiffToMap(diff))
          run.state = RunState.AwaitingConfirm
          run.touch()
          store.save(run)

          events.emit(
            "run.replan",
            run.id,
            Map(
              "reason" -> Json.fromString(observation.reason),
              "diff" -> Json.fromFields(run.replanDiff.get),
            ),
          )
          events.emit("run.planned", run.id, Map("graph" -> GraphSerializer.graphToJson(graph)))

          run.awaitConfirm() match
            case ConfirmAction.Confirm => ()
            case _ =>
              run.state = RunState.Cancelled
              run.touch()
              store.save(run)
              return

    run.summary = Some(graphAgent.summarizeResult(plan, lastResult))
    run.state = if lastResult.success then RunState.Completed else RunState.Error
    run.error = if lastResult.success then None else Some("execution failed")
    run.touch()
    store.save(run)

    val summaryJson = Json.obj(
      "success" -> Json.fromBoolean(lastResult.success),
      "total" -> Json.fromInt(lastResult.total),
      "completed" -> Json.fromInt(lastResult.completed),
      "failed" -> Json.fromInt(lastResult.failed),
      "completion_rate" -> Json.fromDoubleOrNull(lastResult.completionRate),
    )
    events.emit(
      "run.completed",
      run.id,
      Map(
        "summary" -> summaryJson,
        "text" -> Json.fromString(run.summary.getOrElse("")),
        "goal" -> Json.fromString(run.goal),
      ),
    )

  private def planFor(run: RunModel): (TaskPlan, ExecutionGraph) =
    planProvider match
      case Some(provider) => provider(run.goal)
      case None =>
        val writer = Some(new RunEventStreamWriter(run.id, events))
        Await.result(graphAgent.planOnly(run.goal, writer), Duration.Inf)

  private def handleNodeEvent(
      run: RunModel,
      eventType: String,
      nodeId: String,
      payload: Map[String, Json],
  ): Unit =
    if eventType == "node.completed" then
      payload.get("output").flatMap(_.asString).filter(_.nonEmpty).foreach { output =>
        run.nodeOutputs = run.nodeOutputs + (nodeId -> output)
      }
    run.touch()
    store.save(run)
    events.emit(eventType, run.id, payload + ("node_id" -> Json.fromString(nodeId)))

  private def replanDiffToMap(diff: ReplanDiff): Map[String, Json] =
    Map(
      "added" -> diff.added.map(Json.fromString).asJson,
      "removed" -> diff.removed.map(Json.fromString).asJson,
      "updated" -> diff.updated.map(Json.fromString).asJson,
    )
