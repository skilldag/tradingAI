package cragent.session

import cragent.message.ChatMessage
import org.scalatest.funsuite.AnyFunSuite

class CompactionSliceSuite extends AnyFunSuite:

  test("slices turns outside recent window since last compacted user turn") {
    val turns = (0 until 10).flatMap { i =>
      List(
        ChatMessage(role = "user", content = s"msg $i"),
        ChatMessage(role = "assistant", content = s"reply $i"),
      )
    }.toList

    val slice = CompactionSlice.sliceToCompact(turns, lastCompactedUserTurn = 0, recentUserRounds = 6)
    assert(slice.nonEmpty)
    assert(slice.head.content == "msg 0")
    assert(slice.last.content.startsWith("reply"))
    assert(!slice.exists(_.content == "msg 9"))

    val resliced = CompactionSlice.sliceToCompact(turns, lastCompactedUserTurn = 2, recentUserRounds = 6)
    assert(resliced.head.content == "msg 2")
    assert(resliced.exists(_.content == "msg 3"))
    assert(!resliced.exists(_.content == "msg 4"))
  }
