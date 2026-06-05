package crquant.ui

import crquant.research.{AgentLink, ResearchJson, ResearchStore}
import java.nio.file.Path

object ResearchBackend:

  def currentAgentLink: Option[AgentLink] =
    val s = AgentSessionHolder.store.activeSession
    val excerpt = s.summary.trim.take(500)
    Some(AgentLink(s.id, s.label, excerpt))

  def listJson(root: Path, strategyId: Option[String] = None): String =
    val runs = ResearchStore.list(root.resolve("data"), strategyId)
    ResearchJson.runsListJson(runs)

  def getJson(root: Path, id: String): String =
    ResearchStore.get(root.resolve("data"), id) match
      case None    => s"""{"ok":false,"error":"unknown run: ${UiJson.esc(id)}"}"""
      case Some(r) => s"""{"ok":true,"run":${ResearchJson.runCompact(r)}}"""

  def curveJson(root: Path, id: String): String =
    ResearchStore.getCurve(root.resolve("data"), id) match
      case None    => s"""{"ok":false,"error":"no curve for ${UiJson.esc(id)}"}"""
      case Some(c) => s"""{"ok":true,"curve":${ResearchJson.curveCompact(c)}}"""

  def patchNoteJson(root: Path, id: String, body: String): String =
    ResearchJson.noteFromPatch(body) match
      case None => """{"ok":false,"error":"body needs {\"note\":\"...\"}"}"""
      case Some(note) =>
        ResearchStore.updateNote(root.resolve("data"), id, note) match
          case Left(msg)  => s"""{"ok":false,"error":"${UiJson.esc(msg)}"}"""
          case Right(_)   => s"""{"ok":true,"id":"${UiJson.esc(id)}"}"""

  def deleteJson(root: Path, id: String): String =
    val ok = ResearchStore.delete(root.resolve("data"), id)
    s"""{"ok":$ok}"""

  def compareJson(root: Path, body: String): String =
    val ids = io.circe.parser.parse(body).flatMap(_.hcursor.get[List[String]]("runIds")).getOrElse(Nil)
    ResearchStore.compare(root.resolve("data"), ids) match
      case Left(msg) => s"""{"ok":false,"error":"${UiJson.esc(msg)}"}"""
      case Right(rows) =>
        val items = rows.map { case (r, c) =>
          val curve = c.map(ResearchJson.curveCompact).getOrElse("null")
          s"""{"run":${ResearchJson.runCompact(r)},"curve":$curve}"""
        }.mkString(",")
        s"""{"ok":true,"items":[$items]}"""

  def tradesJson(root: Path, id: String): String =
    ResearchStore.getTrades(root.resolve("data"), id) match
      case None    => s"""{"ok":false,"error":"no trades for ${UiJson.esc(id)}"}"""
      case Some(a) => s"""{"ok":true,"trades":${ResearchJson.tradesCompact(a.trades)}}"""

  def activateSessionJson(sessionId: String): String =
    val ok = AgentSessionHolder.store.activateSession(sessionId)
    s"""{"ok":$ok,"sessionId":"${UiJson.esc(sessionId)}"}"""
