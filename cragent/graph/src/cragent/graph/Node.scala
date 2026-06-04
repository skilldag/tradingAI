package cragent.graph

import io.circe.Json

import java.time.Instant

enum NodeState:
  case Pending, Ready, Running, Completed, Failed, Skipped

  def canTransitionTo(target: NodeState): Boolean = (this, target) match
    case (Pending, Ready | Running | Skipped) => true
    case (Ready, Running | Skipped)           => true
    case (Running, Completed | Failed)        => true
    case (Failed, Pending | Skipped)          => true
    case _                                    => false

  def isFinal: Boolean = this == Completed || this == Skipped

  def jsonName: String = this match
    case Pending   => "pending"
    case Ready     => "ready"
    case Running   => "running"
    case Completed => "completed"
    case Failed    => "failed"
    case Skipped   => "skipped"

object NodeState:
  def parse(s: String): NodeState = s.toLowerCase match
    case "ready"     => Ready
    case "running"   => Running
    case "completed" => Completed
    case "failed"    => Failed
    case "skipped"   => Skipped
    case _           => Pending

enum NodeType:
  case Task, ToolCall, Validation

  override def toString: String = this match
    case Task       => "task"
    case ToolCall   => "tool_call"
    case Validation => "validation"

object NodeType:
  def parse(s: String): NodeType = s match
    case "tool_call"  => ToolCall
    case "validation" => Validation
    case _            => Task

final case class ToolBinding(
    toolName: String = "",
    toolNames: List[String] = Nil,
    autoMatch: Boolean = false,
    matchedTools: List[String] = Nil,
    suggestedParams: Option[Map[String, Json]] = None,
)

final case class Node(
    id: String,
    title: String = "",
    description: String = "",
    nodeType: NodeType = NodeType.Task,
    state: NodeState = NodeState.Pending,
    dependencies: List[String] = Nil,
    priority: Int = 1,
    parentId: String = "",
    toolBinding: ToolBinding = ToolBinding(),
    retryCount: Int = 0,
    data: Option[Map[String, Json]] = None,
    createdAt: Instant = Instant.now(),
    updatedAt: Instant = Instant.now(),
    completedAt: Option[Instant] = None,
):
  def transitionTo(target: NodeState): Node =
    if !state.canTransitionTo(target) then
      throw new IllegalStateException(s"invalid state transition: $state -> $target")
    val now = Instant.now()
    copy(
      state = target,
      updatedAt = now,
      completedAt = if target == NodeState.Completed then Some(now) else completedAt,
    )

  def isReady: Boolean = state == NodeState.Ready || state == NodeState.Pending
  def isCompleted: Boolean = state == NodeState.Completed
  def isFailed: Boolean = state == NodeState.Failed
  def incrementRetry: Node = copy(retryCount = retryCount + 1, updatedAt = Instant.now())

enum PlanningState:
  case Init, DataCollection, PlanGeneration, PlanValidation, NextDecision,
    Execution, Observing, Adjusting, Completed, Error

  override def toString: String = this match
    case Init            => "init"
    case DataCollection  => "data_collection"
    case PlanGeneration  => "plan_generation"
    case PlanValidation  => "plan_validation"
    case NextDecision    => "next_decision"
    case Execution       => "execution"
    case Observing       => "observing"
    case Adjusting       => "adjusting"
    case Completed       => "completed"
    case Error           => "error"

final case class NodeResult(
    success: Boolean,
    output: String = "",
    error: Option[String] = None,
    needsInput: Boolean = false,
    needsAdjustment: Boolean = false,
    data: Option[Map[String, Json]] = None,
)
