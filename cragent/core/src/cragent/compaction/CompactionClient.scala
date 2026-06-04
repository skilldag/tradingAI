package cragent.compaction

import cragent.message.ChatMessage
import cragent.openai.OpenAIClient
import io.circe.*
import io.circe.parser.*

import scala.concurrent.{ExecutionContext, Future}

final case class CompactionResult(summary: String, userContextDelta: String)

object CompactionClient:
  def compact(
      client: OpenAIClient,
      systemPrompt: String,
      userMessage: String,
  )(using ec: ExecutionContext): Future[CompactionResult] =
    val messages = List(
      ChatMessage(role = "system", content = systemPrompt),
      ChatMessage(role = "user", content = userMessage),
    )
    client.chatWithTools(messages, Nil).map { resp =>
      parseCompactionResponse(resp.content)
    }

  def parseCompactionResponse(raw: String): CompactionResult =
    val jsonStr = extractJson(raw)
    parse(jsonStr) match
      case Left(err) =>
        throw new IllegalArgumentException(s"compaction JSON parse failed: $err")
      case Right(json) =>
        val c = json.hcursor
        CompactionResult(
          summary = c.get[String]("summary").getOrElse("").trim,
          userContextDelta = c.get[String]("userContextDelta").getOrElse("").trim,
        )

  private def extractJson(raw: String): String =
    val trimmed = raw.trim
    if trimmed.startsWith("{") then trimmed
    else
      val fence = """```(?:json)?\s*([\s\S]*?)```""".r
      fence.findFirstMatchIn(trimmed).map(_.group(1).trim).getOrElse(trimmed)
