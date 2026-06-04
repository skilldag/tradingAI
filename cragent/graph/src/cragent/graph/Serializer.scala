package cragent.graph

import io.circe.*
import io.circe.syntax.*

import java.time.Instant

object GraphSerializer:
  def graphToJson(graph: ExecutionGraph): Json =
    Json.obj(
      "id" -> Json.fromString(graph.id),
      "planning_state" -> Json.fromString(graph.planningState.toString),
      "nodes" -> Json.fromValues(graph.allNodes.map(nodeToJson)),
      "edges" -> Json.fromValues(graph.allEdges.map { e =>
        Json.obj("from" -> Json.fromString(e.from), "to" -> Json.fromString(e.to))
      }),
    )

  def applyPatches(graph: ExecutionGraph, patches: List[NodePatch]): Unit =
    patches.foreach { patch =>
      val node = graph.getNode(patch.id)
      val updated = node.copy(
        title = patch.title.getOrElse(node.title),
        description = patch.description.getOrElse(node.description),
        dependencies = patch.dependencies.getOrElse(node.dependencies),
        updatedAt = Instant.now(),
      )
      graph.updateNode(updated)
      patch.dependencies.foreach(deps => graph.resetIncomingEdges(patch.id, deps))
    }
    graph.validateAcyclic()

  private def nodeToJson(n: Node): Json =
    Json.obj(
      "id" -> Json.fromString(n.id),
      "title" -> Json.fromString(n.title),
      "description" -> Json.fromString(n.description),
      "state" -> Json.fromString(n.state.jsonName),
      "dependencies" -> Json.fromValues(n.dependencies.map(Json.fromString)),
      "priority" -> Json.fromInt(n.priority),
      "node_type" -> Json.fromString(n.nodeType.toString),
    )
