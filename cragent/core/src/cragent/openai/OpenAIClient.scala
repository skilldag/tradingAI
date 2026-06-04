package cragent.openai

import cragent.config.AgentConfig
import cragent.message.*
import cragent.tool.*
import io.circe.*
import io.circe.parser.*
import io.circe.syntax.*
import sttp.client3.*
import sttp.client3.circe.*
import sttp.model.*

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

final class OpenAIClient(config: AgentConfig)(using ec: ExecutionContext):
  private val backend = HttpClientFutureBackend()
  private val httpClient = HttpClient.newHttpClient()

  def chatWithTools(messages: List[ChatMessage], tools: List[ToolDefinition]): Future[LlmResponse] =
    val body = buildRequestBody(messages, tools, stream = false)
    val uri = uri"${config.apiBaseUrl.stripSuffix("/")}/chat/completions"
    val request = basicRequest
      .post(uri)
      .header("Authorization", s"Bearer ${config.apiKey}")
      .contentType("application/json")
      .body(body)
      .response(asJson[Json])

    backend.send(request).flatMap { response =>
      response.body match
        case Right(json) => Future.successful(parseResponse(json))
        case Left(err)   =>
          Future.failed(new RuntimeException(s"LLM API error: $err (status ${response.code})"))
    }

  def chatStreamWithTools(
      messages: List[ChatMessage],
      tools: List[ToolDefinition],
  ): Future[ChatStream] =
    val bodyJson = buildRequestBody(messages, tools, stream = true).noSpaces
    val uri = URI.create(s"${config.apiBaseUrl.stripSuffix("/")}/chat/completions")
    val request = HttpRequest.newBuilder()
      .uri(uri)
      .header("Authorization", s"Bearer ${config.apiKey}")
      .header("Content-Type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString(bodyJson))
      .build()

    Future {
      httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream())
    }.flatMap { response =>
      val status = response.statusCode()
      val inputStream = response.body()
      if status >= 200 && status < 300 then
        Future.successful(SseChatStreamImpl(inputStream))
      else
        val errBody = Using(scala.io.Source.fromInputStream(inputStream))(_.mkString).getOrElse("")
        inputStream.close()
        Future.failed(new RuntimeException(s"LLM API error: $errBody (status $status)"))
    }

  private def buildRequestBody(
      messages: List[ChatMessage],
      tools: List[ToolDefinition],
      stream: Boolean = false,
  ): Json =
    val base = Json.obj(
      "model" -> Json.fromString(config.model),
      "messages" -> Json.fromValues(messages.map(serializeMessage)),
      "stream" -> Json.fromBoolean(stream),
    )
    val withTools =
      if tools.isEmpty then base
      else base.deepMerge(Json.obj("tools" -> Json.fromValues(tools.map(serializeTool))))
    if stream && config.apiThinking then
      withTools.deepMerge(Json.obj("thinking" -> Json.obj("type" -> Json.fromString("enabled"))))
    else withTools

  private def serializeMessage(m: ChatMessage): Json =
    val fields = scala.collection.mutable.ListBuffer(
      "role" -> Json.fromString(m.role),
      "content" -> Json.fromString(m.content),
    )
    m.toolCallId.foreach(id => fields += "tool_call_id" -> Json.fromString(id))
    m.toolCalls.foreach { tcs =>
      fields += "tool_calls" -> Json.fromValues(tcs.map { tc =>
        Json.obj(
          "id" -> Json.fromString(tc.id),
          "type" -> Json.fromString(tc.`type`),
          "function" -> Json.obj(
            "name" -> Json.fromString(tc.name),
            "arguments" -> Json.fromString(tc.arguments.asJson.noSpaces),
          ),
        )
      })
    }
    if m.role == "assistant" && (m.toolCalls.nonEmpty || m.reasoningContent.nonEmpty) then
      fields += "reasoning_content" -> Json.fromString(m.reasoningContent.getOrElse(""))
    Json.obj(fields.toSeq*)

  private def serializeTool(t: ToolDefinition): Json =
    Json.obj(
      "type" -> Json.fromString(t.`type`),
      "function" -> Json.obj(
        "name" -> Json.fromString(t.name),
        "description" -> Json.fromString(t.description),
        "parameters" -> t.parameters.asJson,
      ),
    )

  private def parseResponse(json: Json): LlmResponse =
    val choice = json.hcursor.downField("choices").downArray
    val content = choice.downField("message").downField("content").as[String].getOrElse("")
    val rawToolCalls = choice.downField("message").downField("tool_calls").as[List[Json]].getOrElse(Nil)
    val toolCalls = rawToolCalls.flatMap(parseToolCall)
    val usage = json.hcursor.downField("usage").as[TokenUsage].toOption
    LlmResponse(content, toolCalls, usage)

  private def parseToolCall(tc: Json): Option[ToolCall] =
    for
      id <- tc.hcursor.downField("id").as[String].toOption
      name <- tc.hcursor.downField("function").downField("name").as[String].toOption
      argsRaw <- tc.hcursor.downField("function").downField("arguments").focus
      args <- parseArguments(argsRaw)
      tpe = tc.hcursor.downField("type").as[String].getOrElse("function")
    yield ToolCall(id, name, args, tpe)

  private def parseArguments(raw: Json): Option[Map[String, Json]] =
    raw.asString match
      case Some(s) => parse(s).toOption.flatMap(_.asObject.map(_.toMap))
      case None    => raw.asObject.map(_.toMap)
