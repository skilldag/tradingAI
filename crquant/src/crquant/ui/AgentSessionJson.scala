package crquant.ui

import cragent.session.SessionStore

object AgentSessionJson:

  def sessionJson(store: SessionStore): String =
    val active = store.activeSession
    val turns  = active.turns.filter(t => t.role == "user" || t.role == "assistant")
    val turnJson = turns.map(turnJsonLine).mkString(",")
    val sessions =
      store.listSessions().map { s =>
        val sk = s.scopeKey.fold("null")(k => s""""${esc(k)}"""")
        s"""{"id":"${esc(s.id)}","label":"${esc(s.label)}","summaryPreview":"${esc(s.summaryPreview)}","updatedAt":${s.updatedAt},"active":${s.active},"scopeKey":$sk}"""
      }.mkString(",")
    val activeScope = active.scopeKey.fold("null")(k => s""""${esc(k)}"""")
    s"""{"sessionId":"${esc(active.id)}","scopeKey":$activeScope,"turns":[$turnJson],"sessions":[$sessions]}"""

  def scopeJson(store: SessionStore, key: String): String =
    val session = store.activateScope(key)
    val turns   = session.turns.filter(t => t.role == "user" || t.role == "assistant")
    val turnJson = turns.map(turnJsonLine).mkString(",")
    s"""{"ok":true,"sessionId":"${esc(session.id)}","scopeKey":"${esc(key)}","label":"${esc(session.label)}","turns":[$turnJson]}"""

  def resetScopeJson(store: SessionStore, key: String): String =
    if store.resetScopeTurns(key) then scopeJson(store, key)
    else s"""{"ok":false,"error":"unknown scope: ${esc(key)}"}"""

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
