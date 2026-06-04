package cragent.session

import cragent.compaction.{CompactionClient, CompactionPrompt}
import cragent.config.AgentConfig
import cragent.openai.OpenAIClient

import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

object SessionCompactionRunner:
  def maybeSchedule(
      store: SessionStore,
      client: OpenAIClient,
      config: AgentConfig,
  )(using ec: ExecutionContext): Unit =
    if !config.compactEnabled then return
    val session = store.activeSession
    if session.compacting then return
    if session.userTurnCount - session.lastCompactedUserTurn < config.sessionCompactAfter then return
    if !store.tryBeginCompaction() then return

    Future(runCompaction(store, client)).recover { case NonFatal(e) =>
      System.err.println(s"compaction failed: ${e.getMessage}")
      store.endCompaction()
    }

  private def runCompaction(store: SessionStore, client: OpenAIClient): Unit =
    try
      val session = store.activeSession
      val tree = store.currentTree
      val userTurnCount = session.userTurnCount
      val slice = CompactionSlice.sliceToCompact(
        session.turns,
        session.lastCompactedUserTurn,
        WorkingContext.recentTurns,
      )
      if slice.isEmpty then
        store.updateLastCompactedUserTurn(userTurnCount)
        return

      val userMsg = CompactionPrompt.formatUserMessage(
        tree.userContext,
        session.summary,
        slice,
      )
      import scala.concurrent.Await
      import scala.concurrent.duration.*
      given ec: ExecutionContext = ExecutionContext.global
      val result = Await.result(
        CompactionClient.compact(client, CompactionPrompt.systemPrompt, userMsg),
        Duration.Inf,
      )
      if result.summary.nonEmpty then store.updateSummary(result.summary)
      if result.userContextDelta.nonEmpty then store.appendUserContext(result.userContextDelta)
      store.updateLastCompactedUserTurn(userTurnCount)
    finally
      store.endCompaction()
