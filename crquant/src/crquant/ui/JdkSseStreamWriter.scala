package crquant.ui

import com.sun.net.httpserver.HttpExchange
import cragent.message.{TokenUsage, ToolCall}
import cragent.stream.{StreamEvents, StreamWriter}
import io.circe.*
import io.circe.parser.parse
import io.circe.syntax.*
import java.io.OutputStream
import java.nio.charset.StandardCharsets

final class JdkSseStreamWriter(
    private val out: OutputStream,
    sessionId: String,
    pendingProvider: () => String,
) extends StreamWriter:

  private def emit(eventType: String, data: Json): Unit =
    val payload = s"event: $eventType\ndata: ${data.noSpaces}\n\n"
    out.write(payload.getBytes(StandardCharsets.UTF_8))
    out.flush()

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
    val pending = parse(pendingProvider()).getOrElse(Json.arr())
    emit(
      StreamEvents.ConversationDone,
      Json.obj(
        "content" -> Json.fromString(content),
        "thinking" -> Json.fromString(thinking),
        "usage" -> usage.fold(Json.Null)(_.asJson),
        "sessionId" -> Json.fromString(sessionId),
        "pending" -> pending,
      ),
    )

  def completePlan(content: String): Unit = ()

  def error(message: String): Unit =
    emit(StreamEvents.Error, Json.obj("message" -> Json.fromString(message)))

  def closeSafely(): Unit =
    try out.close()
    catch case _: Exception => ()

object JdkSseStreamWriter:
  def open(ex: HttpExchange, sessionId: String, pendingProvider: () => String): JdkSseStreamWriter =
    ex.getResponseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
    ex.getResponseHeaders.add("Cache-Control", "no-cache")
    ex.sendResponseHeaders(200, 0)
    new JdkSseStreamWriter(ex.getResponseBody, sessionId, pendingProvider)
