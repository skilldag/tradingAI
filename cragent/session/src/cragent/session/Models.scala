package cragent.session

import cragent.message.ChatMessage
import io.circe.*
import io.circe.generic.semiauto.*

final case class PlanRef(
    runId: String,
    goal: String,
    outcome: String,
    completedAt: Long = System.currentTimeMillis(),
)

object PlanRef:
  given Encoder[PlanRef] = deriveEncoder
  given Decoder[PlanRef] = deriveDecoder

final case class ChatSessionNode(
    id: String,
    label: String = "",
    summary: String = "",
    scopeKey: Option[String] = None,
    turns: List[ChatMessage] = Nil,
    plans: List[PlanRef] = Nil,
    lastCompactedUserTurn: Int = 0,
    compacting: Boolean = false,
    createdAt: Long = System.currentTimeMillis(),
    updatedAt: Long = System.currentTimeMillis(),
):
  def touch(): ChatSessionNode = copy(updatedAt = System.currentTimeMillis())

  def userTurnCount: Int = turns.count(_.role == "user")

object ChatSessionNode:
  given Encoder[ChatSessionNode] = deriveEncoder
  given Decoder[ChatSessionNode] = deriveDecoder

final case class MemoryTree(
    userContext: String = "",
    activeSessionId: String = "",
    sessions: List[ChatSessionNode] = Nil,
):
  def activeSession: Option[ChatSessionNode] =
    sessions.find(_.id == activeSessionId)

object MemoryTree:
  given Encoder[MemoryTree] = deriveEncoder
  given Decoder[MemoryTree] = deriveDecoder

final case class SessionListEntry(
    id: String,
    label: String,
    summaryPreview: String,
    updatedAt: Long,
    active: Boolean,
    scopeKey: Option[String] = None,
)

object SessionListEntry:
  given Encoder[SessionListEntry] = deriveEncoder
  given Decoder[SessionListEntry] = deriveDecoder
