package cragent.graph

import cragent.tool.ToolRegistry
import io.circe.Json

import java.time.Instant
import scala.collection.mutable

final case class GraphContext(
    graph: ExecutionGraph,
    registry: Option[ToolRegistry] = None,
    sharedMemory: SharedMemory = new SharedMemory(),
)

trait NodeHandler:
  def execute(node: Node, context: GraphContext): NodeResult

final case class GraphRunResult(
    success: Boolean,
    total: Int,
    completed: Int,
    failed: Int,
    skipped: Int,
    completionRate: Double,
    failedNodes: List[String],
    haltedForAdjustment: Boolean = false,
    adjustmentNodeId: String = "",
)

final class GraphExecutor:
  private val handlers = mutable.Map.empty[NodeType, NodeHandler]
  var onEvent: Option[(String, String, Map[String, Json]) => Unit] = None
  private var _haltedForAdjustment = false
  private var _adjustmentNodeId = ""

  def registerHandler(nodeType: NodeType, handler: NodeHandler): Unit =
    handlers(nodeType) = handler

  def haltedForAdjustment: Boolean = _haltedForAdjustment
  def adjustmentNodeId: String = _adjustmentNodeId

  def execute(graph: ExecutionGraph, context: GraphContext): GraphRunResult =
    graph.validateAcyclic()
    _haltedForAdjustment = false
    _adjustmentNodeId = ""

    val maxIterations = math.max(1, graph.allNodes.size * 4)
    var iteration = 0
    while iteration < maxIterations && !allFinished(graph) && !_haltedForAdjustment do
      val ready = graph.readyNodes
      if ready.isEmpty && !allFinished(graph) then iteration = maxIterations
      else
        ready.foreach { node =>
          if !_haltedForAdjustment then executeNode(node, graph, context)
        }
      iteration += 1
    buildResult(graph)

  private def executeNode(node: Node, graph: ExecutionGraph, context: GraphContext): Unit =
    handlers.get(node.nodeType) match
      case None =>
        graph.updateNode(node.transitionTo(NodeState.Skipped))
      case Some(handler) =>
        var current = node.transitionTo(NodeState.Running)
        graph.updateNode(current)
        emitEvent("node.started", current.id, Map.empty)
        emitContextReady(current, context)

        try
          val result = handler.execute(current, context)
          current = graph.getNode(current.id)
          if result.success then
            current = current.transitionTo(NodeState.Completed)
            context.sharedMemory.put(
              current.id,
              NodeOutput(
                nodeId = current.id,
                title = current.title,
                output = result.output,
                data = result.data,
                completedAt = Instant.now(),
              ),
            )
            emitEvent("node.completed", current.id, Map("output" -> Json.fromString(result.output)))
          else if result.needsAdjustment then
            current = current.transitionTo(NodeState.Failed)
            graph.updateNode(current)
            emitEvent(
              "node.failed",
              current.id,
              Map(
                "error" -> Json.fromString(result.error.getOrElse("needs adjustment")),
                "needs_adjustment" -> Json.fromBoolean(true),
              ),
            )
            graph.planningState = PlanningState.Adjusting
            _haltedForAdjustment = true
            _adjustmentNodeId = current.id
          else
            handleFailure(current, graph, result.error.getOrElse("execution failed"))
            current = graph.getNode(current.id)
        catch
          case ex: Exception =>
            current = graph.getNode(current.id)
            if current.state != NodeState.Running then throw ex
            handleFailure(current, graph, ex.getMessage)
            current = graph.getNode(current.id)

        if !_haltedForAdjustment then graph.updateNode(current)

  private def handleFailure(node: Node, graph: ExecutionGraph, error: String): Unit =
    var current = node.transitionTo(NodeState.Failed)
    if current.retryCount < 3 then
      current = current.incrementRetry.transitionTo(NodeState.Pending)
    else
      emitEvent("node.failed", current.id, Map("error" -> Json.fromString(error)))
    graph.updateNode(current)

  private def emitEvent(eventType: String, nodeId: String, payload: Map[String, Json]): Unit =
    onEvent.foreach(_(eventType, nodeId, payload))

  private def emitContextReady(node: Node, context: GraphContext): Unit =
    if node.dependencies.nonEmpty then
      val available = context.sharedMemory.outputsForDependencies(node.dependencies)
      if available.size == node.dependencies.size then
        emitEvent(
          "node.context_ready",
          node.id,
          Map("inputs_from" -> Json.fromValues(node.dependencies.map(Json.fromString))),
        )

  private def allFinished(graph: ExecutionGraph): Boolean = graph.allNodes.forall(_.state.isFinal)

  private def buildResult(graph: ExecutionGraph): GraphRunResult =
    val s = graph.status
    val failed = graph.nodesByState(NodeState.Failed).map(_.id)
    GraphRunResult(
      success = failed.isEmpty && s.completed == s.total,
      total = s.total,
      completed = s.completed,
      failed = s.failed,
      skipped = s.skipped,
      completionRate = s.completionRate,
      failedNodes = failed,
      haltedForAdjustment = _haltedForAdjustment,
      adjustmentNodeId = _adjustmentNodeId,
    )
