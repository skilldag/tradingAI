package crquant.ui

import cragent.session.SessionStore

object AgentSessionJson:

  def sessionJson(store: SessionStore): String =
    val active = store.activeSession
    val turns  = active.turns.filter(t => t.role == "user" || t.role == "assistant")
    val turnJson = turns.map(turnJsonLine).mkString(",")
    val sessions =
      store.listSessions().map { s =>
        s"""{"id":"${esc(s.id)}","label":"${esc(s.label)}","summaryPreview":"${esc(s.summaryPreview)}","updatedAt":${s.updatedAt},"active":${s.active}}"""
      }.mkString(",")
    s"""{"sessionId":"${esc(active.id)}","turns":[$turnJson],"sessions":[$sessions]}"""

  private def turnJsonLine(t: cragent.message.ChatMessage): String =
    val base = s"""{"role":"${t.role}","content":"${esc(t.content)}""""
    val reason =
      t.reasoningContent.fold("")(r => s""","reasoningContent":"${esc(r)}"""")
    val tools = t.toolCalls.fold("")(tc =>
      s""","toolCalls":[${tc.map(x => s"""{"name":"${esc(x.name)}"}""").mkString(",")}]""",
    )
    base + reason + tools + "}"

  def newSessionJson(store: SessionStore): String =
    val id = store.startNewSession()
    s"""{"sessionId":"${esc(id)}"}"""

  def mergeJson(store: SessionStore, sourceIds: List[String]): String =
    val count = store.mergeSessionsIntoActive(sourceIds)
    s"""{"ok":true,"sessionId":"${esc(store.activeSession.id)}","mergedCount":$count}"""

  private def esc(s: String): String = UiJson.esc(s)
