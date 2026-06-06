package cragent.session

import cragent.message.ChatMessage
import org.scalatest.funsuite.AnyFunSuite

import java.nio.file.Files

class SessionStoreScopeIntegration extends AnyFunSuite:

  test("activateScope isolates and reuses sessions per scopeKey") {
    val dir = Files.createTempDirectory("cr-agent-scope")
    try
      val store = new SessionStore(dir.toString)
      store.activateScope("strategy:a")
      val idA = store.activeSession.id
      store.appendTurns(List(ChatMessage("user", "edit a")))

      store.activateScope("strategy:b")
      val idB = store.activeSession.id
      assert(idB != idA)

      store.activateScope("strategy:a")
      assert(store.activeSession.id == idA)
      assert(store.activeSession.turns.exists(_.content == "edit a"))

      store.activateScope("global")
      assert(store.activeSession.id != idA)
      assert(store.activeSession.id != idB)
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
