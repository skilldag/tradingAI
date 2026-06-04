package cragent.run

import cragent.graph.{ExecutionGraph, TaskPlan}
import io.circe.Json

import java.time.Instant
import java.util.concurrent.LinkedBlockingQueue

enum RunState:
  case Created, Planning, AwaitingConfirm, Executing, Completed, Error, Replanning, Cancelled

  override def toString: String = this match
    case Created          => "created"
    case Planning         => "planning"
    case AwaitingConfirm  => "awaiting_confirm"
    case Executing        => "executing"
    case Completed        => "completed"
    case Error            => "error"
    case Replanning       => "replanning"
    case Cancelled        => "cancelled"

object RunState:
  def parse(s: String): RunState = s match
    case "created"           => Created
    case "planning"          => Planning
    case "awaiting_confirm"  => AwaitingConfirm
    case "executing"         => Executing
    case "completed"         => Completed
    case "error"             => Error
    case "replanning"        => Replanning
    case "cancelled"         => Cancelled
    case other               => throw new IllegalArgumentException(s"unknown run state: $other")

enum ConfirmAction:
  case Confirm, Cancel, Replan

final class RunModel(
    val id: String,
    val goal: String,
    var state: RunState = RunState.Created,
    var plan: Option[TaskPlan] = None,
    var graph: Option[ExecutionGraph] = None,
    var summary: Option[String] = None,
    var error: Option[String] = None,
    var nodeOutputs: Map[String, String] = Map.empty,
    var observerReason: Option[String] = None,
    var replanDiff: Option[Map[String, Json]] = None,
    val createdAt: Instant = Instant.now(),
    var updatedAt: Instant = Instant.now(),
):
  private val confirmQueue = new LinkedBlockingQueue[ConfirmAction]()

  def awaitConfirm(): ConfirmAction = confirmQueue.take()
  def signalConfirm(action: ConfirmAction): Unit = confirmQueue.put(action)
  def touch(): Unit = updatedAt = Instant.now()
