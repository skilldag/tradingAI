package cragent.agent

import cragent.config.AgentConfig
import cragent.message.*
import cragent.openai.{ChatStream, OpenAIClient}
import cragent.stream.StreamWriter
import cragent.tool.{EchoTool, ToolRegistry}
import io.circe.Json
import org.scalatest.funsuite.AnyFunSuite

import scala.collection.mutable
import scala.concurrent.Await
import scala.concurrent.duration.*

class StreamingToolLoopSuite extends AnyFunSuite:

  private given scala.concurrent.ExecutionContext =
    scala.concurrent.ExecutionContext.global

  private final class FakeChatStream(
      chunks: List[(String, String)],
      finalResp: LlmResponse,
  ) extends ChatStream:
    private var idx = 0
    def readChunk(): scala.concurrent.Future[Option[(String, String)]] =
      scala.concurrent.Future.successful(
        if idx < chunks.size then
          val c = chunks(idx)
          idx += 1
          Some(c)
        else None,
      )
    def getFinalResponse(): LlmResponse = finalResp
    def close(): Unit = ()

  test("tool round emits thinking, final round emits content_delta") {
    val rec = mutable.ArrayBuffer.empty[String]
    val writer = new StreamWriter:
      def writeThinking(c: String, r: Int, rep: Boolean = true): Unit =
        rec += s"think:$c:round=$r"
      def writeThinkingDelta(d: String, r: Int): Unit = rec += s"thinkDelta:$d"
      def writeContentDelta(d: String): Unit = rec += s"delta:$d"
      def writeToolCall(tcs: List[ToolCall]): Unit = rec += s"tool:${tcs.map(_.name).mkString(",")}"
      def complete(c: String, t: String, u: Option[TokenUsage]): Unit =
        rec += s"done:$c"
      def completePlan(c: String): Unit = ()
      def error(m: String): Unit = rec += s"err:$m"

    val toolCall = ToolCall("tc1", "echo", Map("text" -> Json.fromString("hi")))
    val round1 = new FakeChatStream(
      chunks = List(("", "plan "), ("", "tool")),
      finalResp = LlmResponse(content = "plan tool", toolCalls = List(toolCall)),
    )
    val round2 = new FakeChatStream(
      chunks = Nil,
      finalResp = LlmResponse(content = "final answer"),
    )
    val streams = Iterator(round1, round2)
    val registry = new ToolRegistry
    registry.register(new EchoTool)
    val config = AgentConfig(apiKey = "k", maxThinkingSteps = 25)
    val client = new OpenAIClient(config)

    val result = Await.result(
      StreamingToolLoop.runWithStreamFactory(
        client = client,
        registry = registry,
        config = config,
        systemPrompt = "sys",
        userMessage = "hi",
        history = Nil,
        writer = writer,
        streamFactory = (_, _) => scala.concurrent.Future.successful(streams.next()),
      ),
      10.seconds,
    )

    assert(result._1 == "final answer")
    assert(rec.exists(_.startsWith("delta:plan")))
    assert(rec.exists(_.startsWith("delta:tool")))
    assert(rec.exists(_.startsWith("tool:echo")))
    assert(rec.exists(_.startsWith("delta:fi")))
    assert(rec.exists(_.startsWith("delta:na")))
    assert(rec.exists(_.startsWith("done:final answer")))
  }
