package cragent.session

import cragent.message.ChatMessage
import org.scalatest.funsuite.AnyFunSuite

import java.nio.file.Files

class SessionStoreMergeIntegration extends AnyFunSuite:

  test("mergeSessionsIntoActive appends summaries from source sessions") {
    val dir = Files.createTempDirectory("cr-agent-merge")
    try
      val store = new SessionStore(dir.toString)
      store.updateSummary("active baseline")
      val firstId = store.activeSession.id
      store.appendTurns(List(ChatMessage("user", "first chat")))

      store.startNewSession()
      store.updateSummary("second session summary")
      val secondId = store.activeSession.id

      store.startNewSession()
      val activeId = store.activeSession.id
      assert(activeId != firstId)
      assert(activeId != secondId)

      val merged = store.mergeSessionsIntoActive(List(firstId, secondId))
      assert(merged == 2)
      val summary = store.activeSession.summary
      assert(summary.contains("active baseline"))
      assert(summary.contains("second session summary"))
      assert(summary.contains(firstId))
      assert(summary.contains(secondId))
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
