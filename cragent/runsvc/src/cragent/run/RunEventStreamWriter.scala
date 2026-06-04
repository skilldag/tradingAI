package cragent.run

import cragent.message.*
import cragent.stream.StreamWriter
import io.circe.Json
import io.circe.syntax.*

final class RunEventStreamWriter(runId: String, events: EventBus) extends StreamWriter:
  def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit =
    events.emit(
      "thinking",
      runId,
      Map(
        "content" -> Json.fromString(content),
        "replace" -> Json.fromBoolean(replace),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeThinkingDelta(delta: String, toolRound: Int): Unit =
    events.emit(
      "thinking",
      runId,
      Map(
        "delta" -> Json.fromString(delta),
        "replace" -> Json.fromBoolean(false),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeContentDelta(delta: String): Unit =
    events.emit("content_delta", runId, Map("delta" -> Json.fromString(delta)))

  def writeToolCall(toolCalls: List[ToolCall]): Unit =
    events.emit("tool_call", runId, Map("tool_calls" -> toolCalls.asJson))

  def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit = ()

  def completePlan(content: String): Unit =
    events.emit("plan_done", runId, Map("content" -> Json.fromString(content)))

  def error(message: String): Unit =
    events.emit("error", runId, Map("message" -> Json.fromString(message)))
