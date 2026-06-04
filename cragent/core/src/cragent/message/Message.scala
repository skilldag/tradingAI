package cragent.message

import io.circe.*
import io.circe.generic.semiauto.*

final case class ChatMessage(
    role: String,
    content: String = "",
    reasoningContent: Option[String] = None,
    toolCallId: Option[String] = None,
    toolCalls: Option[List[ToolCall]] = None,
)

object ChatMessage:
  given Encoder[ChatMessage] = deriveEncoder
  given Decoder[ChatMessage] = deriveDecoder

final case class ToolCall(
    id: String,
    name: String,
    arguments: Map[String, Json],
    `type`: String = "function",
)

object ToolCall:
  given Encoder[ToolCall] = deriveEncoder
  given Decoder[ToolCall] = deriveDecoder

final case class TokenUsage(
    promptTokens: Int = 0,
    completionTokens: Int = 0,
    totalTokens: Int = 0,
)

object TokenUsage:
  given Encoder[TokenUsage] = deriveEncoder
  given Decoder[TokenUsage] = deriveDecoder

final case class LlmResponse(
    content: String = "",
    toolCalls: List[ToolCall] = Nil,
    usage: Option[TokenUsage] = None,
    reasoningContent: String = "",
)

final case class ToolCallResult(
    id: String,
    name: String,
    content: String,
)

final case class ExecutionResult(
    success: Boolean,
    output: String = "",
    error: Option[String] = None,
)
