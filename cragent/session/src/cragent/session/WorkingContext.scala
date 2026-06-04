package cragent.session

import cragent.message.ChatMessage

final case class WorkingContext(
    contextBlock: String,
    recentMessages: List[ChatMessage],
)

object WorkingContext:
  def build(session: ChatSessionNode, tree: MemoryTree): WorkingContext =
    val recentN = recentTurns
    val planLimit = 5
    val summaryMax = summaryMaxChars

    val context = new StringBuilder
    context.append("## Session Context\n")
    if tree.userContext.nonEmpty then
      context.append(tree.userContext).append("\n\n")

    context.append("### Topic Summary\n")
    val summary = session.summary.trim
    if summary.isEmpty then context.append("(none yet)\n")
    else context.append(truncate(summary, summaryMax)).append("\n")

    val recentPlans = session.plans.takeRight(planLimit)
    if recentPlans.nonEmpty then
      context.append("\n### Recent Plans\n")
      recentPlans.foreach { p =>
        context.append(s"- [${p.runId}] ${p.goal} → ${p.outcome}\n")
      }

    WorkingContext(
      contextBlock = context.result(),
      recentMessages = recentMessages(session.turns, recentN),
    )

  def recentTurns: Int =
    sys.env.get("CR_AGENT_SESSION_RECENT_TURNS").flatMap(s => scala.util.Try(s.toInt).toOption).getOrElse(6).clamp(1, 50)

  def summaryMaxChars: Int =
    sys.env.get("CR_AGENT_SESSION_SUMMARY_MAX").flatMap(s => scala.util.Try(s.toInt).toOption).getOrElse(800).clamp(100, 4000)

  def recentMessages(turns: List[ChatMessage], maxUserRounds: Int): List[ChatMessage] =
    if turns.isEmpty then Nil else turns.drop(recentWindowStartIndex(turns, maxUserRounds))

  def recentWindowStartIndex(turns: List[ChatMessage], maxUserRounds: Int): Int =
    if turns.isEmpty then 0
    else
      var userSeen = 0
      var startIdx = turns.length
      var i = turns.length - 1
      while i >= 0 do
        if turns(i).role == "user" then
          userSeen += 1
          startIdx = i
          if userSeen >= maxUserRounds then i = -1
        i -= 1
      startIdx

  private def truncate(text: String, max: Int): String =
    if text.length <= max then text else text.take(max) + "[truncated]"

  extension (n: Int)
    private def clamp(min: Int, max: Int): Int =
      if n < min then min else if n > max then max else n
