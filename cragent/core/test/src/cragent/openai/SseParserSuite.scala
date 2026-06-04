package cragent.openai

import org.scalatest.funsuite.AnyFunSuite

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class SseParserSuite extends AnyFunSuite:

  test("parses content and reasoning_content deltas and DONE") {
    val raw = """data: {"choices":[{"delta":{"reasoning_content":"think"}}]}

data: {"choices":[{"delta":{"content":"Hi"}}]}

data: [DONE]

"""
    val bytes = raw.replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8)
    val parser = SseParser(new ByteArrayInputStream(bytes))
    try
      assert(parser.next().get.data.contains("reasoning_content"))
      assert(parser.next().get.data.contains("content"))
      assert(parser.next().get.data == "[DONE]")
      assert(parser.next().isEmpty)
    finally
      parser.close()
  }
