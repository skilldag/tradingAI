package cragent.tool

import cragent.message.*
import io.circe.*
import io.circe.generic.semiauto.*

final case class ToolParameterProperty(
    `type`: String,
    description: String,
    enumValues: Option[List[String]] = None,
)

object ToolParameterProperty:
  given Encoder[ToolParameterProperty] = deriveEncoder
  given Decoder[ToolParameterProperty] = deriveDecoder

final case class ToolParameters(
    `type`: String = "object",
    properties: Map[String, ToolParameterProperty] = Map.empty,
    required: List[String] = Nil,
)

object ToolParameters:
  given Encoder[ToolParameters] = deriveEncoder
  given Decoder[ToolParameters] = deriveDecoder

final case class ToolDefinition(
    name: String,
    description: String,
    parameters: ToolParameters,
    `type`: String = "function",
)

object ToolDefinition:
  given Encoder[ToolDefinition] = deriveEncoder
  given Decoder[ToolDefinition] = deriveDecoder

trait Tool:
  def name: String
  def description: String
  def parameters: ToolParameters
  def execute(args: Map[String, Json]): ExecutionResult
  def definition: ToolDefinition = ToolDefinition(name, description, parameters)

final class ToolRegistry:
  private var tools = Map.empty[String, Tool]

  def register(tool: Tool): Unit =
    tools = tools + (tool.name -> tool)

  def definitions: List[ToolDefinition] = tools.values.map(_.definition).toList

  def execute(name: String, args: Map[String, Json]): ExecutionResult =
    tools.get(name) match
      case Some(tool) => tool.execute(args)
      case None       => ExecutionResult(success = false, error = Some(s"unknown tool: $name"))

  def executeAll(calls: List[ToolCall]): List[ToolCallResult] =
    calls.map { call =>
      val result = execute(call.name, call.arguments)
      ToolCallResult(
        id = call.id,
        name = call.name,
        content = if result.success then result.output else result.error.getOrElse("execution failed"),
      )
    }

final class EchoTool extends Tool:
  def name = "echo"
  def description = "Echo back the input text."
  def parameters = ToolParameters(
    properties = Map(
      "text" -> ToolParameterProperty("string", "The text to echo back"),
    ),
    required = List("text"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val text = args.get("text").flatMap(_.asString).getOrElse("")
    ExecutionResult(success = true, output = s"ECHO: $text")
