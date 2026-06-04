package cragent.run

import cragent.graph.*
import cragent.graph.GraphSerializer
import io.circe.*
import io.circe.syntax.*

import scala.collection.mutable

object RunJson:
  def runToJson(run: RunModel): Json =
    val fields = mutable.ListBuffer(
      "id" -> Json.fromString(run.id),
      "goal" -> Json.fromString(run.goal),
      "state" -> Json.fromString(run.state.toString),
      "summary" -> run.summary.map(Json.fromString).getOrElse(Json.Null),
      "error" -> run.error.map(Json.fromString).getOrElse(Json.Null),
      "created_at" -> Json.fromString(run.createdAt.toString),
      "updated_at" -> Json.fromString(run.updatedAt.toString),
    )
    run.graph.foreach(g => fields += "graph" -> GraphSerializer.graphToJson(g))
    if run.nodeOutputs.nonEmpty then
      fields += "node_outputs" -> Json.fromFields(run.nodeOutputs.map { case (k, v) =>
        k -> Json.fromString(v)
      })
    run.observerReason.foreach(r => fields += "observer_reason" -> Json.fromString(r))
    run.replanDiff.foreach(d => fields += "replan_diff" -> Json.fromFields(d))
    Json.obj(fields.toSeq*)
