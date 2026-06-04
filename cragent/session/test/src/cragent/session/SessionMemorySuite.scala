package cragent.session

import cragent.message.ChatMessage
import org.scalatest.funsuite.AnyFunSuite

import java.nio.file.{Files, Paths}
import scala.jdk.CollectionConverters.*

class SessionMemorySuite extends AnyFunSuite:

  test("persists tree and builds working context with recent turns only") {
    val dir = Files.createTempDirectory("cr-agent-session-test")
    try
      val store1 = new SessionStore(dir.toString)

      (0 until 10).foreach { i =>
        store1.appendTurns(
          List(
            ChatMessage(role = "user", content = s"msg $i"),
            ChatMessage(role = "assistant", content = s"reply $i"),
          ),
        )
      }
      store1.recordPlan("run_1", "analyze graph", "README done")

      val store2 = new SessionStore(dir.toString)
      assert(store2.currentTree.sessions.size == 1)
      assert(store2.activeSession.turns.size == 20)
      assert(store2.activeSession.plans.size == 1)
      assert(store2.activeSession.plans.head.goal == "analyze graph")

      val working = WorkingContext.build(store2.activeSession, store2.currentTree)
      assert(working.contextBlock.contains("analyze graph"))
      assert(working.contextBlock.contains("README done"))

      val userMsgs = working.recentMessages.filter(_.role == "user")
      assert(userMsgs.size == 6)
      assert(userMsgs.head.content == "msg 4")
      assert(userMsgs.last.content == "msg 9")
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
