package cragent.run

import io.circe.Json

import scala.collection.mutable

final class EventBus:
  private val listeners = mutable.ListBuffer.empty[Map[String, Json] => Unit]
  private val lock = new AnyRef

  def subscribe(listener: Map[String, Json] => Unit): Unit =
    lock.synchronized(listeners += listener)

  def publish(event: Map[String, Json]): Unit =
    val snapshot = lock.synchronized(listeners.toList)
    snapshot.foreach(_(event))

  def emit(eventType: String, runId: String, payload: Map[String, Json] = Map.empty): Unit =
    publish(Map("type" -> Json.fromString(eventType), "run_id" -> Json.fromString(runId)) ++ payload)
