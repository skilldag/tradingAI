package crquant.ui

import cragent.message.ChatMessage
import cragent.session.SessionStore
import munit.FunSuite
import java.nio.file.Files

class AgentScopeSessionIntegration extends FunSuite:

  test("scope json activates isolated sessions per scopeKey") {
    val dir = Files.createTempDirectory("crq-agent-scope")
    try
      val store = new SessionStore(dir.toString)
      store.activateScope("strategy:a")
      store.appendTurns(List(ChatMessage("user", "hello a")))
      val jsonA = AgentSessionJson.scopeJson(store, "strategy:a")
      assert(jsonA.contains("hello a"))
      assert(jsonA.contains("strategy:a"))

      val jsonB = AgentSessionJson.scopeJson(store, "strategy:b")
      assert(jsonB.contains("strategy:b"))
      assert(!jsonB.contains("hello a"))

      store.activateScope("strategy:a")
      assert(store.activeSession.turns.exists(_.content == "hello a"))

      val globalJson = AgentSessionJson.scopeJson(store, "global")
      assert(globalJson.contains("\"scopeKey\":\"global\""))
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
