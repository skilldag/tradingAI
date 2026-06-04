package crquant.ui

import cragent.message.{TokenUsage, ToolCall}
import cragent.stream.StreamEvents
import munit.FunSuite
import java.io.ByteArrayOutputStream

class JdkSseStreamWriterIntegration extends FunSuite:

  test("sse writer emits thinking tool_call content_delta and extended conversation_done") {
    val buf = new ByteArrayOutputStream()
    val w = new JdkSseStreamWriter(
      buf,
      sessionId = "sess-1",
      pendingProvider = () => """[{"id":"p1","summary":"scan"}]""",
    )
    w.writeThinking("plan step", toolRound = 0, replace = true)
    w.writeToolCall(List(ToolCall("t1", "crquant_pool_status", Map.empty)))
    w.writeContentDelta("hel")
    w.writeContentDelta("lo")
    w.complete("hello", "plan step", Some(TokenUsage(1, 2, 3)))
    val out = buf.toString("UTF-8")
    assert(out.contains(s"event: ${StreamEvents.Thinking}"))
    assert(out.contains("plan step"))
    assert(out.contains(s"event: ${StreamEvents.ToolCall}"))
    assert(out.contains("crquant_pool_status"))
    assert(out.contains(s"event: ${StreamEvents.ContentDelta}"))
    assert(out.contains(s"event: ${StreamEvents.ConversationDone}"))
    assert(out.contains(""""sessionId":"sess-1""""))
    assert(out.contains(""""id":"p1""""))
    assert(out.contains(""""content":"hello""""))
  }
