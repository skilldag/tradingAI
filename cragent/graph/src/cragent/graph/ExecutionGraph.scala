package cragent.graph

import io.circe.Json

import java.time.Instant
import scala.collection.mutable

final case class Edge(from: String, to: String, edgeType: String = "dependency")

final case class GraphStatus(
    total: Int,
    pending: Int,
    running: Int,
    completed: Int,
    failed: Int,
    skipped: Int,
    completionRate: Double,
)

final class ExecutionGraph(
    val id: String = s"graph_${System.currentTimeMillis()}",
    var planningState: PlanningState = PlanningState.Init,
    val createdAt: Instant = Instant.now(),
    var updatedAt: Instant = Instant.now(),
):
  private val nodes = mutable.Map.empty[String, Node]
  private val edges = mutable.Map.empty[String, Edge]
  private val data = mutable.Map.empty[String, Json]

  def addNode(node: Node): Unit =
    require(node.id.nonEmpty, "node ID cannot be empty")
    require(!nodes.contains(node.id), s"duplicate node ID: ${node.id}")
    nodes(node.id) = node
    touch()

  def removeNode(nodeId: String): Unit =
    nodes.remove(nodeId).getOrElse(throw new NoSuchElementException(s"node not found: $nodeId"))
    edges.filterInPlace((_, e) => e.from != nodeId && e.to != nodeId)
    touch()

  def getNode(nodeId: String): Node =
    nodes.getOrElse(nodeId, throw new NoSuchElementException(s"node not found: $nodeId"))

  def allNodes: List[Node] = nodes.values.toList

  def nodesByState(state: NodeState): List[Node] = allNodes.filter(_.state == state)

  def updateNode(node: Node): Unit =
    require(nodes.contains(node.id), s"node not found: ${node.id}")
    nodes(node.id) = node
    touch()

  def addEdge(edge: Edge): Unit =
    require(nodes.contains(edge.from), s"edge from-node not found: ${edge.from}")
    require(nodes.contains(edge.to), s"edge to-node not found: ${edge.to}")
    val key = edgeKey(edge.from, edge.to)
    require(!edges.contains(key), s"duplicate edge: $key")
    edges(key) = edge
    touch()

  def removeEdge(from: String, to: String): Unit =
    edges.remove(edgeKey(from, to)).getOrElse(throw new NoSuchElementException(s"edge not found: $from→$to"))
    touch()

  def allEdges: List[Edge] = edges.values.toList

  def edgesFor(nodeId: String): List[Edge] = allEdges.filter(e => e.from == nodeId || e.to == nodeId)

  def addDependencies(deps: Map[String, List[String]]): Unit =
    deps.foreach { case (nodeId, depIds) =>
      depIds.foreach(depId => addEdge(Edge(from = depId, to = nodeId)))
    }

  def resetIncomingEdges(nodeId: String, depIds: List[String]): Unit =
    edges.filterInPlace((_, e) => e.to != nodeId)
    depIds.foreach(depId => addEdge(Edge(from = depId, to = nodeId)))
    touch()

  def validateAcyclic(): Unit =
    val _ = topologicalSort

  def topologicalSort: List[Node] =
    val inDegree = nodes.keys.map(_ -> 0).to(mutable.Map)
    edges.values.foreach(e => inDegree(e.to) = inDegree.getOrElse(e.to, 0) + 1)

    val queue = mutable.Queue.from(inDegree.filter(_._2 == 0).keys)
    val result = mutable.ListBuffer.empty[Node]

    while queue.nonEmpty do
      val id = queue.dequeue()
      result += nodes(id)
      edgesFor(id).filter(_.from == id).foreach { e =>
        val deg = inDegree(e.to) - 1
        inDegree(e.to) = deg
        if deg == 0 then queue.enqueue(e.to)
      }

    if result.size < nodes.size then
      throw new IllegalStateException("graph contains a cycle (topological sort incomplete)")
    result.toList

  def readyNodes: List[Node] =
    allNodes.filter { node =>
      if !node.isReady then false
      else if node.dependencies.isEmpty then true
      else node.dependencies.forall { depId =>
        nodes.get(depId).exists(_.state.isFinal)
      }
    }

  def setData(key: String, value: Json): Unit =
    data(key) = value
    touch()

  def getData(key: String): Option[Json] = data.get(key)

  def status: GraphStatus =
    val total = nodes.size
    if total == 0 then GraphStatus(0, 0, 0, 0, 0, 0, 0.0)
    else
      val pending = nodesByState(NodeState.Pending).size + nodesByState(NodeState.Ready).size
      val running = nodesByState(NodeState.Running).size
      val completed = nodesByState(NodeState.Completed).size
      val failed = nodesByState(NodeState.Failed).size
      val skipped = nodesByState(NodeState.Skipped).size
      GraphStatus(total, pending, running, completed, failed, skipped, completed.toDouble / total)

  private def edgeKey(from: String, to: String): String = s"$from→$to"
  private def touch(): Unit = updatedAt = Instant.now()
