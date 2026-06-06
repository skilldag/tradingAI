package cragent.session

import cragent.message.ChatMessage
import io.circe.parser.*
import io.circe.syntax.*

import java.nio.file.{Files, Paths}
import java.security.SecureRandom

final class SessionStore(dir: String = SessionStore.defaultDir):
  private var tree: MemoryTree = loadOrCreate()
  ensureActiveSession()

  def currentTree: MemoryTree = tree

  def appendTurns(messages: List[ChatMessage]): Unit =
    val session = activeSession
    val withTurns = session.copy(turns = session.turns ++ messages)
    val labeled =
      if withTurns.label.isEmpty then
        messages.find(_.role == "user") match
          case Some(first) => withTurns.copy(label = truncateLabel(first.content))
          case None        => withTurns
      else withTurns
    updateActive(labeled.touch())
    save()

  def clearActive(): Unit =
    createSession()
    save()

  def startNewSession(): String =
    clearActive()
    activeSession.id

  def activateSession(id: String): Boolean =
    if !tree.sessions.exists(_.id == id) then false
    else
      tree = tree.copy(activeSessionId = id)
      save()
      true

  def sessionForScope(key: String): ChatSessionNode =
    tree.sessions.find(s => s.scopeKey.contains(key)) match
      case Some(s) => s
      case None    => adoptOrCreateScoped(key)

  def activateScope(key: String): ChatSessionNode =
    val session = sessionForScope(key)
    tree = tree.copy(activeSessionId = session.id)
    save()
    session

  def resetScopeTurns(key: String): Boolean =
    tree.sessions.find(s => s.scopeKey.contains(key)) match
      case None => false
      case Some(s) =>
        updateActive(s.copy(turns = Nil, label = "", lastCompactedUserTurn = 0).touch())
        save()
        true

  def listSessions(): List[SessionListEntry] =
    val activeId = tree.activeSessionId
    tree.sessions.sortBy(-_.updatedAt).map { s =>
      val previewSource =
        if s.summary.trim.nonEmpty then s.summary.trim
        else s.label.trim
      SessionListEntry(
        id = s.id,
        label = s.label,
        summaryPreview = truncatePreview(previewSource),
        updatedAt = s.updatedAt,
        active = s.id == activeId,
        scopeKey = s.scopeKey,
      )
    }

  def mergeSessionsIntoActive(sourceIds: List[String]): Int =
    val activeId = tree.activeSessionId
    val unique   = sourceIds.distinct.filter(id => id != activeId && tree.sessions.exists(_.id == id))
    if unique.isEmpty then return 0

    val blocks = unique.flatMap { id =>
      tree.sessions.find(_.id == id).map { s =>
        val text = if s.summary.trim.nonEmpty then s.summary.trim else s.label.trim
        val title = if s.label.nonEmpty then s.label else id
        s"### Merged from [$id · $title]\n$text"
      }
    }
    val blockText = blocks.mkString("\n\n")
    val active    = activeSession
    val mergedSummary =
      if active.summary.trim.isEmpty then blockText
      else s"${active.summary.trim}\n\n$blockText"
    updateActive(active.copy(summary = mergedSummary).touch())
    save()
    unique.size

  def recordPlan(runId: String, goal: String, outcome: String): Unit =
    val session = activeSession
    val updated = session.copy(plans = session.plans :+ PlanRef(runId, goal, outcome)).touch()
    updateActive(updated)
    save()

  def updateSummary(summary: String): Unit =
    updateActive(activeSession.copy(summary = summary).touch())
    save()

  def updateUserContext(text: String): Unit =
    tree = tree.copy(userContext = text)
    save()

  def appendUserContext(text: String): Unit =
    val trimmed = text.trim
    if trimmed.nonEmpty then
      val merged =
        if tree.userContext.trim.isEmpty then trimmed
        else s"${tree.userContext.trim}\n$trimmed"
      updateUserContext(merged)

  def clearUserContext(): Unit =
    updateUserContext("")

  def tryBeginCompaction(): Boolean =
    val session = activeSession
    if session.compacting then false
    else
      updateActive(session.copy(compacting = true).touch())
      save()
      true

  def endCompaction(): Unit =
    updateActive(activeSession.copy(compacting = false).touch())
    save()

  def updateLastCompactedUserTurn(count: Int): Unit =
    updateActive(activeSession.copy(lastCompactedUserTurn = count).touch())
    save()

  def activeSession: ChatSessionNode =
    ensureActiveSession()
    tree.activeSession.get

  private def updateActive(session: ChatSessionNode): Unit =
    tree = tree.copy(sessions = tree.sessions.map(s => if s.id == session.id then session else s))

  private def loadOrCreate(): MemoryTree =
    val path = memoryPath
    if !Files.exists(path) then MemoryTree()
    else
      decode[MemoryTree](Files.readString(path)) match
        case Right(t) => t
        case Left(err) =>
          System.err.println(s"session store load failed: $err, starting fresh")
          MemoryTree()

  private def save(): Unit =
    Files.createDirectories(Paths.get(dir))
    Files.writeString(memoryPath, tree.asJson.spaces2)

  private def memoryPath = Paths.get(dir, SessionStore.MemoryFile)

  private def ensureActiveSession(): Unit =
    if tree.activeSession.isEmpty then
      createSession()
      if tree.sessions.nonEmpty then save()

  private def createSession(): Unit =
    val id = s"s_${System.currentTimeMillis()}_${randomHex(3)}"
    val node = ChatSessionNode(id = id)
    tree = tree.copy(
      sessions = tree.sessions :+ node,
      activeSessionId = id,
    )

  private def adoptOrCreateScoped(key: String): ChatSessionNode =
    if key == "global" then adoptLegacyGlobal().getOrElse(createScoped(key))
    else createScoped(key)

  private def createScoped(key: String): ChatSessionNode =
    val id = s"s_${System.currentTimeMillis()}_${randomHex(3)}"
    val node = ChatSessionNode(id = id, scopeKey = Some(key))
    tree = tree.copy(sessions = tree.sessions :+ node, activeSessionId = id)
    save()
    node

  private def adoptLegacyGlobal(): Option[ChatSessionNode] =
    val unscoped = tree.sessions.filter(s => s.scopeKey.isEmpty && s.turns.nonEmpty)
    if unscoped.size == 1 then
      val adopted = unscoped.head.copy(scopeKey = Some("global")).touch()
      updateActive(adopted)
      save()
      Some(adopted)
    else None

  private def randomHex(bytes: Int): String =
    val arr = Array.fill[Byte](bytes)(0)
    new SecureRandom().nextBytes(arr)
    arr.map(b => f"$b%02x").mkString

  private def truncateLabel(text: String, max: Int = 40): String =
    val stripped = text.trim
    if stripped.length <= max then stripped else stripped.take(max) + "..."

  private def truncatePreview(text: String, max: Int = 120): String =
    truncateLabel(text, max)

object SessionStore:
  val MemoryFile = "memory.json"
  private val DefaultDir = "~/.squant"

  def defaultDir: String =
    val raw =
      sys.env.get("SQUANT_SESSION_DIR")
        .orElse(sys.env.get("CR_AGENT_SESSION_DIR"))
        .getOrElse(DefaultDir)
    val home = sys.env.getOrElse("HOME", "/tmp")
    if raw.startsWith("~") then raw.replaceFirst("~", home) else raw
