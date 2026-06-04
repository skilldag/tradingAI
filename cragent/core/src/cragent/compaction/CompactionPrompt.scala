package cragent.compaction

import cragent.message.ChatMessage

object CompactionPrompt:
  val systemPrompt: String =
    """You compress chat history for a coding agent session.
      |
      |Return ONLY valid JSON (no markdown fences):
      |{"summary":"...","userContextDelta":"..."}
      |
      |summary: rolling topic summary for the current session (concise, <= 800 chars).
      |userContextDelta: NEW stable user profile facts to APPEND (empty string if none).
      |
      |userContextDelta MAY include: identity/role, language/style preferences, long-term project context.
      |userContextDelta MUST NOT include: temporary dates, one-off Q&A, session-specific bugs, chit-chat.
      |
      |If existing summary/user context is provided, merge and refine; do not repeat verbatim.""".stripMargin

  def formatUserMessage(
      existingUserContext: String,
      existingSummary: String,
      turnsToCompact: List[ChatMessage],
  ): String =
    val turnsBlock = turnsToCompact
      .map(m => s"[${m.role}] ${m.content.trim}")
      .mkString("\n")
    s"""Existing user context:
       |${blankOr(existingUserContext)}
       |
       |Existing topic summary:
       |${blankOr(existingSummary)}
       |
       |Conversation to compress:
       |$turnsBlock""".stripMargin

  private def blankOr(text: String): String =
    if text.trim.isEmpty then "(none)" else text.trim
