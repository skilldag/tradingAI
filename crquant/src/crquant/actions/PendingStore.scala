package crquant.actions

import java.nio.file.{Files, Path}
import java.time.{Duration, Instant}
import java.util.UUID
import scala.collection.mutable
import scala.util.Try

final class PendingStore(
    maxSize: Int = 5,
    ttl: Duration = Duration.ofMinutes(30),
    persistPath: Option[Path] = None,
):
  private val items = mutable.LinkedHashMap.empty[String, PendingAction]
  loadFromDisk()

  def add(kind: PendingKind, summary: String, payload: Map[String, String]): PendingAction =
    expireOld()
    while items.size >= maxSize do items.remove(items.head._1)
    val p = PendingAction(UUID.randomUUID().toString.take(8), kind, summary, payload)
    items(p.id) = p
    persist()
    p

  def get(id: String): Option[PendingAction] =
    expireOld()
    items.get(id)

  def remove(id: String): Boolean =
    expireOld()
    val ok = items.remove(id).isDefined
    if ok then persist()
    ok

  def list(): List[PendingAction] =
    expireOld()
    items.values.toList

  private def expireOld(): Unit =
    val cutoff = Instant.now().minus(ttl)
    val before = items.size
    items.filterInPlace((_, p) => p.createdAt.isAfter(cutoff))
    if items.size != before then persist()

  private def loadFromDisk(): Unit =
    persistPath.foreach { path =>
      if Files.exists(path) then
        PendingStoreJson.decodeList(Files.readString(path)) match
          case Right(list) =>
            list.foreach { p =>
              if p.createdAt.isAfter(Instant.now().minus(ttl)) then items(p.id) = p
            }
          case Left(err) =>
            System.err.println(s"pending load failed: $err")
    }

  private def persist(): Unit =
    persistPath.foreach { path =>
      Files.createDirectories(path.getParent)
      Files.writeString(path, PendingStoreJson.encodeList(items.values.toList))
    }

/** 轻量 JSON，避免 PendingAction 与 circe 循环依赖 */
object PendingStoreJson:

  def encodeList(list: List[PendingAction]): String =
    val body = list.map(encodeOne).mkString(",")
    s"[$body]"

  def decodeList(json: String): Either[String, List[PendingAction]] =
    val trimmed = json.trim
    if trimmed == "[]" then Right(Nil)
    else if !trimmed.startsWith("[") then Left("expected array")
    else
      val inner = trimmed.stripPrefix("[").stripSuffix("]").trim
      if inner.isEmpty then Right(Nil)
      else
        val objs = splitObjects(inner)
        var acc  = List.empty[PendingAction]
        var err: Option[String] = None
        objs.foreach { obj =>
          if err.isEmpty then
            decodeOne(obj) match
              case Left(e)  => err = Some(e)
              case Right(p) => acc = acc :+ p
        }
        err.fold[Either[String, List[PendingAction]]](Right(acc))(Left(_))

  private def encodeOne(p: PendingAction): String =
    val payload = p.payload.map { case (k, v) => s""""${esc(k)}":"${esc(v)}"""" }.mkString(",")
    s"""{"id":"${esc(p.id)}","kind":"${p.kind.productPrefix}","summary":"${esc(p.summary)}","payload":{$payload},"createdAt":"${p.createdAt}"}"""

  private def decodeOne(json: String): Either[String, PendingAction] =
    val id = str(json, "id").getOrElse(return Left("missing id"))
    val kind = str(json, "kind").flatMap(parseKind).getOrElse(return Left("missing kind"))
    val summary = str(json, "summary").getOrElse("")
    val payload = mapField(json, "payload")
    val created = str(json, "createdAt").flatMap(s => Try(Instant.parse(s)).toOption).getOrElse(Instant.now())
    Right(PendingAction(id, kind, summary, payload, created))

  private def parseKind(s: String): Option[PendingKind] = s match
    case "InitPool"      => Some(PendingKind.InitPool)
    case "SaveWatchlist" => Some(PendingKind.SaveWatchlist)
    case "Scan"               => Some(PendingKind.Scan)
    case "SaveStrategyScript" => Some(PendingKind.SaveStrategyScript)
    case "CreateUserStrategy" => Some(PendingKind.CreateUserStrategy)
    case _                    => None

  private def str(json: String, key: String): Option[String] =
    s""""$key"\\s*:\\s*"([^"]*)"""".r.findFirstMatchIn(json).map(_.group(1))

  private def mapField(json: String, key: String): Map[String, String] =
    s""""$key"\\s*:\\s*\\{([^}]*)\\}""".r.findFirstMatchIn(json).map(_.group(1)) match
      case None    => Map.empty
      case Some(b) =>
        """"(\w+)"\s*:\s*"([^"]*)"""".r.findAllMatchIn(b).map(m => m.group(1) -> m.group(2)).toMap

  private def splitObjects(inner: String): List[String] =
    val buf = StringBuilder()
    var depth = 0
    var objs = List.empty[String]
    inner.foreach { c =>
      if c == '{' then depth += 1
      if depth > 0 then buf.append(c)
      if c == '}' then
        depth -= 1
        if depth == 0 then
          objs = objs :+ buf.toString
          buf.clear()
    }
    objs

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
