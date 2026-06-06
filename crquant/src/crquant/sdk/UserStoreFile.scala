package crquant.sdk

import java.nio.file.{Files, Path}
import scala.collection.mutable.ListBuffer
import scala.util.matching.Regex

/** userStore 持久化 — JSON 子集（string / number / boolean） */
object UserStoreFile:

  private val NumPat: Regex = "^-?[0-9]+(\\.[0-9]+)?$".r

  def path(dataRoot: Path, strategyId: String): Path =
    dataRoot.resolve(s"strategies/$strategyId.user_store.json")

  def load(dataRoot: Path, strategyId: String): Map[String, Any] =
    val p = path(dataRoot, strategyId)
    if !Files.exists(p) then Map.empty
    else parse(Files.readString(p))

  def save(dataRoot: Path, strategyId: String, store: Map[String, Any]): Unit =
    val p = path(dataRoot, strategyId)
    Files.createDirectories(p.getParent)
    Files.writeString(p, serialize(store))

  private def serialize(store: Map[String, Any]): String =
    val items = store.toSeq.sortBy(_._1).map { case (k, v) =>
      val jv = v match
        case s: String  => s""""${esc(s)}""""
        case b: Boolean => b.toString
        case i: Int     => i.toString
        case l: Long    => l.toString
        case d: Double  => d.toString
        case other      => s""""${esc(other.toString)}""""
      s""""${esc(k)}":$jv"""
    }
    s"{${items.mkString(",")}}"

  private def parse(json: String): Map[String, Any] =
    val body = json.trim.stripPrefix("{").stripSuffix("}")
    if body.isEmpty then Map.empty
    else splitPairs(body).flatMap { case (k, v) => parseValue(v).map(k -> _) }.toMap

  private def splitPairs(body: String): List[(String, String)] =
    val buf   = new StringBuilder
    var depth = 0
    var inStr = false
    var esc   = false
    val pairs = ListBuffer.empty[(String, String)]
    body.foreach { c =>
      if esc then
        buf.append(c)
        esc = false
      else if c == '\\' && inStr then
        esc = true
        buf.append(c)
      else if c == '"' then
        inStr = !inStr
        buf.append(c)
      else if !inStr && c == '{' then
        depth += 1
        buf.append(c)
      else if !inStr && c == '}' then
        depth -= 1
        buf.append(c)
      else if !inStr && c == ',' && depth == 0 then
        addPair(buf.toString, pairs)
        buf.clear()
      else buf.append(c)
    }
    if buf.nonEmpty then addPair(buf.toString, pairs)
    pairs.toList

  private def addPair(raw: String, out: ListBuffer[(String, String)]): Unit =
    val idx = raw.indexOf(':')
    if idx > 0 then
      val k = raw.substring(0, idx).trim.stripPrefix("\"").stripSuffix("\"")
      val v = raw.substring(idx + 1).trim
      out += k -> v

  private def parseValue(raw: String): Option[Any] =
    val v = raw.trim
    if v == "true" then Some(true)
    else if v == "false" then Some(false)
    else if v.startsWith("\"") then Some(v.stripPrefix("\"").stripSuffix("\"").replace("\\\"", "\""))
    else NumPat.findFirstMatchIn(v).flatMap { m =>
      if m.matched.contains('.') then Some(m.matched.toDouble) else Some(m.matched.toInt)
    }

  private def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")
