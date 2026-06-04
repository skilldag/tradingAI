package crquant.ui

import cragent.message.ChatMessage
import cragent.session.SessionStore
import munit.FunSuite
import java.nio.file.Files

class AgentSessionApiIntegration extends FunSuite:

  test("session json new and merge") {
    val dir = Files.createTempDirectory("crq-agent-session")
    try
      val store = new SessionStore(dir.toString)
      store.updateSummary("pool discussion")
      val oldId = store.activeSession.id
      store.appendTurns(List(ChatMessage("user", "hello pool")))

      store.startNewSession()
      store.updateSummary("strategy notes")
      val srcId = store.activeSession.id

      store.startNewSession()
      val newJson = AgentSessionJson.newSessionJson(store)
      assert(newJson.contains("sessionId"))

      val merged = store.mergeSessionsIntoActive(List(oldId, srcId))
      assert(merged == 2)
      val json = AgentSessionJson.sessionJson(store)
      assert(json.contains("pool discussion"))
      assert(json.contains("strategy notes"))
      assert(json.contains("\"sessions\""))
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
