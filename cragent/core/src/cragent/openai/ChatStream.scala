package cragent.openai

import cragent.message.*
import io.circe.*
import io.circe.parser.*
import scala.collection.mutable
import scala.concurrent.{ExecutionContext, Future}

trait ChatStream:
  def readChunk(): Future[Option[(String, String)]]
  def getFinalResponse(): LlmResponse
  def close(): Unit

final class SseChatStreamImpl private (
    input: java.io.InputStream,
)(using ec: ExecutionContext)
    extends ChatStream:
  private val parser = SseParser(input)
  private var finished = false
  private val contentAcc = new StringBuilder
  private val reasoningAcc = new StringBuilder
  private val toolCallBuilders = mutable.Map.empty[Int, ToolCallBuilder]
  private var usage: Option[TokenUsage] = None

  def readChunk(): Future[Option[(String, String)]] = Future {
    if finished then None
    else
      var chunk: Option[(String, String)] = None
      while chunk.isEmpty && !finished do
        parser.next() match
          case None =>
            finished = true
          case Some(event) =>
            if event.data == "[DONE]" then finished = true
            else
              val (reasoningDelta, contentDelta) = processEvent(event.data)
              if reasoningDelta.nonEmpty || contentDelta.nonEmpty then
                chunk = Some((reasoningDelta, contentDelta))
      chunk
  }

  def getFinalResponse(): LlmResponse =
    LlmResponse(
      content = contentAcc.toString,
      toolCalls = toolCallBuilders.toSeq.sortBy(_._1).flatMap(_._2.toToolCall).toList,
      usage = usage,
      reasoningContent = reasoningAcc.toString,
    )

  def close(): Unit =
    finished = true
    parser.close()

  private def processEvent(data: String): (String, String) =
    parse(data) match
      case Left(_) => ("", "")
      case Right(json) =>
        json.hcursor.downField("usage").as[TokenUsage].toOption.foreach(u => usage = Some(u))
        val delta = json.hcursor.downField("choices").downArray.downField("delta")
        val reasoningDelta = delta.downField("reasoning_content").as[String].getOrElse("")
        val contentDelta = delta.downField("content").as[String].getOrElse("")
        if reasoningDelta.nonEmpty then reasoningAcc.append(reasoningDelta)
        if contentDelta.nonEmpty then contentAcc.append(contentDelta)
        mergeToolCallDeltas(delta.downField("tool_calls").focus)
        (reasoningDelta, contentDelta)

  private def mergeToolCallDeltas(raw: Option[Json]): Unit =
    raw.flatMap(_.asArray).foreach { arr =>
      arr.foreach { tc =>
        val idx = tc.hcursor.downField("index").as[Int].getOrElse(0)
        val builder = toolCallBuilders.getOrElseUpdate(idx, ToolCallBuilder())
        tc.hcursor.downField("id").as[String].foreach(id => builder.id = Some(id))
        tc.hcursor.downField("type").as[String].foreach(tpe => builder.`type` = tpe)
        val fn = tc.hcursor.downField("function")
        fn.downField("name").as[String].foreach(name => builder.name = Some(name))
        fn.downField("arguments").as[String].foreach(args => builder.arguments.append(args))
      }
    }

  private final class ToolCallBuilder:
    var id: Option[String] = None
    var name: Option[String] = None
    val arguments = new StringBuilder
    var `type`: String = "function"

    def toToolCall: Option[ToolCall] =
      for
        callId <- id
        callName <- name
        args <- parseArguments(Json.fromString(arguments.toString))
      yield ToolCall(callId, callName, args, `type`)

  private def parseArguments(raw: Json): Option[Map[String, Json]] =
    raw.asString match
      case Some(s) if s.isEmpty => Some(Map.empty)
      case Some(s) => parse(s).toOption.flatMap(_.asObject.map(_.toMap))
      case None    => raw.asObject.map(_.toMap)

object SseChatStreamImpl:
  def apply(input: java.io.InputStream)(using ExecutionContext): SseChatStreamImpl =
    new SseChatStreamImpl(input)
