package cragent.graph

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.message.ChatMessage
import cragent.openai.OpenAIClient
import cragent.tool.ToolRegistry
import io.circe.*
import io.circe.parser.*

import scala.concurrent.{ExecutionContext, Future}

final class LlmNodeHandler(
    config: AgentConfig,
    client: OpenAIClient,
    registry: ToolRegistry,
)(using ec: ExecutionContext)
    extends NodeHandler:

  override def execute(node: Node, context: GraphContext): NodeResult =
    val systemPrompt = buildSystemPrompt(node)
    val userPrompt = buildUserPrompt(node, context)
    val agent = new Agent(config, client, registry)

    try
      import scala.concurrent.Await
      import scala.concurrent.duration.*
      val result = Await.result(agent.run(systemPrompt, userPrompt), Duration.Inf)
      NodeResult(success = true, output = result, data = parseStructuredOutput(result))
    catch
      case ex: Exception =>
        NodeResult(success = false, error = Some(ex.getMessage), needsAdjustment = true)

  private def buildSystemPrompt(node: Node): String =
    s"""You are a task execution agent. Your job is to complete the assigned task.
       |
       |Task: ${node.title}
       |Description: ${node.description}
       |
       |You are working as part of a larger plan. Complete this task efficiently.
       |Context from completed dependency tasks is included in the user message when available.""".stripMargin

  private def buildUserPrompt(node: Node, context: GraphContext): String =
    val depOutputs = context.sharedMemory.outputsForDependencies(node.dependencies)
    val ctxBlock =
      if depOutputs.nonEmpty then
        s"## Context from completed tasks\n\n${context.sharedMemory.toPromptContext(node.dependencies)}\n"
      else ""
    s"$ctxBlock Execute the task: ${node.title}\n\n${node.description}"

  private def parseStructuredOutput(text: String): Option[Map[String, Json]] =
    val content = text.trim
    val jsonStr =
      if content.startsWith("{") then content
      else JsonExtract.stripFences(content)
    parse(jsonStr).toOption.flatMap(_.asObject.map(_.toMap))
