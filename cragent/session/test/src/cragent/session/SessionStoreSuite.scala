package cragent.session

import org.scalatest.funsuite.AnyFunSuite

import java.nio.file.Files

class SessionStoreSuite extends AnyFunSuite:

  test("userContext and compact fields persist across reload") {
    val dir = Files.createTempDirectory("cr-agent-store-suite")
    try
      val store1 = new SessionStore(dir.toString)
      store1.updateUserContext("Scala dev")
      store1.appendUserContext("prefer concise replies")
      store1.tryBeginCompaction()
      store1.updateLastCompactedUserTurn(6)
      store1.endCompaction()

      val store2 = new SessionStore(dir.toString)
      assert(store2.currentTree.userContext.contains("Scala dev"))
      assert(store2.currentTree.userContext.contains("prefer concise replies"))
      assert(store2.activeSession.lastCompactedUserTurn == 6)
      assert(!store2.activeSession.compacting)

      store2.clearUserContext()
      assert(store2.currentTree.userContext.isEmpty)
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
