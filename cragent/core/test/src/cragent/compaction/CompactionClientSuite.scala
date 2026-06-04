package cragent.compaction

import org.scalatest.funsuite.AnyFunSuite

class CompactionClientSuite extends AnyFunSuite:

  test("parseCompactionResponse extracts summary and userContextDelta from JSON") {
    val raw =
      """{"summary":"Discussed session memory.","userContextDelta":"User prefers concise answers."}"""
    val result = CompactionClient.parseCompactionResponse(raw)
    assert(result.summary == "Discussed session memory.")
    assert(result.userContextDelta == "User prefers concise answers.")

    val fenced =
      """```json
        |{"summary":"Topic A","userContextDelta":""}
        |```""".stripMargin
    val fencedResult = CompactionClient.parseCompactionResponse(fenced)
    assert(fencedResult.summary == "Topic A")
    assert(fencedResult.userContextDelta.isEmpty)
  }
