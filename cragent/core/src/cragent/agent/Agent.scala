package cragent.agent

import cragent.config.AgentConfig
import cragent.message.*
import cragent.openai.OpenAIClient
import cragent.tool.ToolRegistry

import scala.concurrent.{ExecutionContext, Future}

final class Agent(config: AgentConfig, client: OpenAIClient, registry: ToolRegistry)(using
    ec: ExecutionContext,
):
  def run(systemPrompt: String, userMessage: String): Future[String] =
    runTurn(systemPrompt, userMessage).map(_._1)

  def runTurn(
      systemPrompt: String,
      userMessage: String,
      history: List[ChatMessage] = Nil,
      writer: Option[cragent.stream.StreamWriter] = None,
  ): Future[(String, List[ChatMessage])] =
    val enrichedSystem =
      if config.stream then s"$systemPrompt\n\n${StreamingToolLoop.ThinkingPromptSuffix}"
      else systemPrompt
    writer match
      case Some(w) if config.stream =>
        StreamingToolLoop.run(client, registry, config, enrichedSystem, userMessage, history, w)
      case _ =>
        val turnMessages = scala.collection.mutable.ListBuffer.empty[ChatMessage]
        val userMsg = ChatMessage(role = "user", content = userMessage)
        turnMessages += userMsg

        val initialMessages =
          ChatMessage(role = "system", content = enrichedSystem) :: history ::: List(userMsg)

        loop(initialMessages, turnMessages.toList, step = 0)

  private def loop(
      messages: List[ChatMessage],
      turnMessages: List[ChatMessage],
      step: Int,
  ): Future[(String, List[ChatMessage])] =
    if step >= config.maxThinkingSteps then
      Future.failed(new RuntimeException(s"agent exceeded max ${config.maxThinkingSteps} iterations"))
    else
      client.chatWithTools(messages, registry.definitions).flatMap { response =>
        if response.toolCalls.isEmpty then
          val assistant = ChatMessage(role = "assistant", content = response.content)
          Future.successful((response.content, turnMessages :+ assistant))
        else
          val assistant = ChatMessage(
            role = "assistant",
            content = response.content,
            toolCalls = Some(response.toolCalls),
          )
          val results = registry.executeAll(response.toolCalls)
          val toolMsgs = results.map(r =>
            ChatMessage(role = "tool", content = r.content, toolCallId = Some(r.id)),
          )
          loop((messages :+ assistant) ++ toolMsgs, (turnMessages :+ assistant) ++ toolMsgs, step + 1)
      }
