package cragent.session

import cragent.message.ChatMessage

object CompactionSlice:
  def sliceToCompact(
      turns: List[ChatMessage],
      lastCompactedUserTurn: Int,
      recentUserRounds: Int,
  ): List[ChatMessage] =
    if turns.isEmpty then Nil
    else
      val recentStart = WorkingContext.recentWindowStartIndex(turns, recentUserRounds)
      val compactFrom = userTurnStartIndex(turns, lastCompactedUserTurn + 1)
      if compactFrom >= recentStart then Nil
      else turns.slice(compactFrom, recentStart)

  private def userTurnStartIndex(turns: List[ChatMessage], userTurnNumber: Int): Int =
    if userTurnNumber <= 1 then 0
    else
      var seen = 0
      var i = 0
      while i < turns.length do
        if turns(i).role == "user" then
          seen += 1
          if seen == userTurnNumber then return i
        i += 1
      turns.length
