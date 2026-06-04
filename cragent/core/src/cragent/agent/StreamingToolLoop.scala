package cragent.agent

import cragent.config.AgentConfig
import cragent.message.*
import cragent.openai.{ChatStream, OpenAIClient}
import cragent.stream.StreamWriter
import cragent.tool.{ToolDefinition, ToolRegistry}

import scala.concurrent.{ExecutionContext, Future}

object StreamingToolLoop:
  val ThinkingPromptSuffix =
    """在调用工具或给出最终答案之前，先用 1-3 句话说明你的理解与下一步。
      |最终结论仅在无 tool_calls 的最后一轮输出。""".stripMargin

  private val contentDeltaChunkSize = 2

  def run(
      client: OpenAIClient,
      registry: ToolRegistry,
      config: AgentConfig,
      systemPrompt: String,
      userMessage: String,
      history: List[ChatMessage],
      writer: StreamWriter,
  )(using ec: ExecutionContext): Future[(String, List[ChatMessage])] =
    runWithStreamFactory(
      client,
      registry,
      config,
      systemPrompt,
      userMessage,
      history,
      writer,
      (msgs, tools) => client.chatStreamWithTools(msgs, tools),
    )

  def consumeStream(
      stream: ChatStream,
      writer: StreamWriter,
      toolRound: Int = 0,
  )(using ec: ExecutionContext): Future[LlmResponse] =
    processStream(stream, toolRound, writer).map(_._1)

  def runWithStreamFactory(
      client: OpenAIClient,
      registry: ToolRegistry,
      config: AgentConfig,
      systemPrompt: String,
      userMessage: String,
      history: List[ChatMessage],
      writer: StreamWriter,
      streamFactory: (List[ChatMessage], List[ToolDefinition]) => Future[ChatStream],
  )(using ec: ExecutionContext): Future[(String, List[ChatMessage])] =
    val userMsg = ChatMessage(role = "user", content = userMessage)
    val initialMessages =
      ChatMessage(role = "system", content = systemPrompt) :: history ::: List(userMsg)
    loop(
      messages = initialMessages,
      turnMessages = List(userMsg),
      iteration = 0,
      config = config,
      registry = registry,
      writer = writer,
      streamFactory = streamFactory,
    )

  private def loop(
      messages: List[ChatMessage],
      turnMessages: List[ChatMessage],
      iteration: Int,
      config: AgentConfig,
      registry: ToolRegistry,
      writer: StreamWriter,
      streamFactory: (List[ChatMessage], List[ToolDefinition]) => Future[ChatStream],
  )(using ec: ExecutionContext): Future[(String, List[ChatMessage])] =
    if iteration >= config.maxThinkingSteps then
      Future.failed(
        new IllegalStateException(s"超过最大工具轮数 (${config.maxThinkingSteps})"),
      )
    else
      streamFactory(messages, registry.definitions).flatMap { stream =>
        processStream(stream, iteration, writer).flatMap { case (resp, contentStreamed) =>
          val contentStr = resp.content
          val strippedReasoning = stripContentFromReasoning(resp.reasoningContent, contentStr)
          if resp.toolCalls.isEmpty then
            if contentStr.nonEmpty && !contentStreamed then emitContentDelta(writer, contentStr)
            val assistant = ChatMessage(role = "assistant", content = contentStr)
            writer.complete(contentStr, strippedReasoning, resp.usage)
            Future.successful((contentStr, turnMessages :+ assistant))
          else
            if contentStr.nonEmpty && !contentStreamed then
              writer.writeThinking(contentStr, iteration, replace = true)
            writer.writeToolCall(resp.toolCalls)
            val assistant = ChatMessage(
              role = "assistant",
              content = contentStr,
              reasoningContent =
                if strippedReasoning.nonEmpty then Some(strippedReasoning) else None,
              toolCalls = Some(resp.toolCalls),
            )
            val results = registry.executeAll(resp.toolCalls)
            val toolMsgs = results.map(r =>
              ChatMessage(role = "tool", content = r.content, toolCallId = Some(r.id)),
            )
            loop(
              messages = (messages :+ assistant) ++ toolMsgs,
              turnMessages = (turnMessages :+ assistant) ++ toolMsgs,
              iteration = iteration + 1,
              config = config,
              registry = registry,
              writer = writer,
              streamFactory = streamFactory,
            )
        }
      }

  private def processStream(
      stream: ChatStream,
      iteration: Int,
      writer: StreamWriter,
  )(using ec: ExecutionContext): Future[(LlmResponse, Boolean)] =
    val reasoningBuf = new StringBuilder
    val contentBuf = new StringBuilder
    var reasoningChunkCount = 0
    var contentStreamed = false

    def readAll(): Future[Unit] =
      stream.readChunk().flatMap {
        case None => Future.successful(())
        case Some((reasoningDelta, contentDelta)) =>
          if reasoningDelta.nonEmpty then
            reasoningChunkCount += 1
            reasoningBuf.append(reasoningDelta)
            writer.writeThinkingDelta(reasoningDelta, iteration)
          if contentDelta.nonEmpty then
            contentBuf.append(contentDelta)
            writer.writeContentDelta(contentDelta)
            contentStreamed = true
          readAll()
      }

    readAll()
      .map { _ =>
        val resp = stream.getFinalResponse()
        if reasoningChunkCount == 0 && resp.reasoningContent.nonEmpty then
          writer.writeThinking(
            stripContentFromReasoning(resp.reasoningContent, resp.content),
            iteration,
            replace = true,
          )
        val mergedResp =
          if resp.reasoningContent.nonEmpty || reasoningBuf.nonEmpty then
            val mergedReasoning =
              if reasoningBuf.nonEmpty then reasoningBuf.toString else resp.reasoningContent
            resp.copy(
              reasoningContent = stripContentFromReasoning(mergedReasoning, resp.content),
            )
          else resp
        (mergedResp, contentStreamed)
      }
      .andThen { case _ => stream.close() }

  private def emitContentDelta(writer: StreamWriter, content: String): Unit =
    if content.length <= contentDeltaChunkSize then writer.writeContentDelta(content)
    else
      var i = 0
      while i < content.length do
        val end = math.min(i + contentDeltaChunkSize, content.length)
        writer.writeContentDelta(content.substring(i, end))
        i = end

  private[agent] def stripContentFromReasoning(reasoning: String, content: String): String =
    if content.isEmpty then reasoning
    else if reasoning == content then ""
    else
      val nr = normalizeForCompare(reasoning)
      val nc = normalizeForCompare(content)
      if nc.nonEmpty && nr == nc then ""
      else if reasoning.endsWith(content) then reasoning.dropRight(content.length).trim
      else
        val maxLen = math.min(reasoning.length, content.length)
        val exactOverlap = (1 to maxLen)
          .findLast(k => reasoning.takeRight(k) == content.take(k))
          .getOrElse(0)
        if exactOverlap > 0 then reasoning.dropRight(exactOverlap).trim
        else if nc.isEmpty then reasoning
        else if !nr.endsWith(nc) then reasoning
        else
          val toRemove = (content.length to reasoning.length)
            .find(len => normalizeForCompare(reasoning.takeRight(len)) == nc)
            .getOrElse(0)
          if toRemove > 0 then reasoning.dropRight(toRemove).trim else reasoning

  private def normalizeForCompare(s: String): String = s.trim.replaceAll("\\s+", " ")
