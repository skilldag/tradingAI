package cragent.server

import cragent.message.*
import cragent.stream.*
import io.circe.*
import io.circe.syntax.*
import org.apache.pekko.http.scaladsl.model.sse.ServerSentEvent
import org.apache.pekko.stream.scaladsl.SourceQueueWithComplete

final class SseStreamWriter(queue: SourceQueueWithComplete[ServerSentEvent]) extends StreamWriter:
  private def emit(eventType: String, data: Json): Unit =
    queue.offer(ServerSentEvent(eventType = Some(eventType), data = data.noSpaces))

  def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit =
    emit(
      StreamEvents.Thinking,
      Json.obj(
        "content" -> Json.fromString(content),
        "replace" -> Json.fromBoolean(replace),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeThinkingDelta(delta: String, toolRound: Int): Unit =
    emit(
      StreamEvents.Thinking,
      Json.obj(
        "delta" -> Json.fromString(delta),
        "replace" -> Json.fromBoolean(false),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeContentDelta(delta: String): Unit =
    emit(StreamEvents.ContentDelta, Json.obj("delta" -> Json.fromString(delta)))

  def writeToolCall(toolCalls: List[ToolCall]): Unit =
    emit(StreamEvents.ToolCall, Json.obj("tool_calls" -> toolCalls.asJson))

  def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit =
    emit(
      StreamEvents.ConversationDone,
      Json.obj(
        "content" -> Json.fromString(content),
        "thinking" -> Json.fromString(thinking),
        "usage" -> usage.fold(Json.Null)(u => u.asJson),
      ),
    )
    queue.complete()

  def completePlan(content: String): Unit = ()

  def error(message: String): Unit =
    emit(StreamEvents.Error, Json.obj("message" -> Json.fromString(message)))
