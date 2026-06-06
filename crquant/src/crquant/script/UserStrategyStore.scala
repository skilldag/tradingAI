package crquant.script

import crquant.sdk.ScalaScriptSession
import crquant.workshop.{StrategyCatalog, StrategyCatalogEntry, StrategySpec}
import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.parser.*
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.time.Instant

final case class UserStrategyMeta(
    id: String,
    title: String,
    summary: String = "",
    createdAt: Instant,
)

object UserStrategyMeta:
  given Encoder[UserStrategyMeta] = deriveEncoder
  given Decoder[UserStrategyMeta] = deriveDecoder

final case class UserStrategyIndex(strategies: List[UserStrategyMeta])

object UserStrategyIndex:
  given Encoder[UserStrategyIndex] = deriveEncoder
  given Decoder[UserStrategyIndex] = deriveDecoder

/** 用户自建策略元数据（data/strategies/user-index.json） */
object UserStrategyStore:

  private val IdPattern = "^[a-z][a-z0-9_]{2,31}$".r

  def indexPath(dataRoot: Path): Path =
    StrategySourceStore.strategiesDir(dataRoot).resolve("user-index.json")

  def list(dataRoot: Path): List[UserStrategyMeta] =
    loadIndex(dataRoot).strategies.sortBy(_.createdAt)(using Ordering[Instant].reverse)

  def listIds(dataRoot: Path): Set[String] =
    list(dataRoot).map(_.id).toSet

  def get(dataRoot: Path, id: String): Option[UserStrategyMeta] =
    list(dataRoot).find(_.id == id)

  def exists(dataRoot: Path, id: String): Boolean =
    get(dataRoot, id).isDefined

  def validateNewId(id: String, dataRoot: Path): Either[String, Unit] =
    if id.isBlank then Left("id 不能为空")
    else if !IdPattern.matches(id) then Left("id 须为小写字母开头，仅含 a-z0-9_，长度 3–32")
    else if StrategyCatalog.builtinIds.contains(id) then Left(s"id 与内置策略冲突: $id")
    else if exists(dataRoot, id) then Left(s"策略 id 已存在: $id")
    else Right(())

  /** 时间戳 id：`s_{epochMillis}`，满足目录 id 规则且无需用户输入 */
  def newId(dataRoot: Path): String =
    var n  = 0
    var id = ""
    while
      id = if n == 0 then s"s_${System.currentTimeMillis()}"
           else s"s_${System.currentTimeMillis()}_$n"
      StrategyCatalog.builtinIds.contains(id) || exists(dataRoot, id)
    do n += 1
    id

  def create(
      dataRoot: Path,
      title: String,
      source: Option[String] = None,
      id: Option[String] = None,
  ): Either[String, UserStrategyMeta] =
    val t = title.trim
    if t.isEmpty then Left("title 不能为空")
    else
      val resolvedId = id.map(_.trim).filter(_.nonEmpty).getOrElse(newId(dataRoot))
      validateNewId(resolvedId, dataRoot).flatMap { _ =>
        val script = source.getOrElse(StrategySourceStore.starterText())
        if !StrategySourceStore.isScalaSource(script) then Left("策略脚本须为 Scala SDK（.sc）")
        else
          val compiled =
            if source.isDefined then ScalaScriptSession.validate(script)
            else Right(())
          compiled.flatMap { _ =>
            Files.createDirectories(StrategySourceStore.strategiesDir(dataRoot))
            val meta = UserStrategyMeta(resolvedId, t, createdAt = Instant.now())
            val next = loadIndex(dataRoot).copy(strategies = meta :: loadIndex(dataRoot).strategies)
            Files.writeString(indexPath(dataRoot), next.asJson.spaces2)
            Files.writeString(StrategySourceStore.userPath(dataRoot, resolvedId), script)
            Right(meta)
          }
      }

  def toCatalogEntry(meta: UserStrategyMeta): StrategyCatalogEntry =
    StrategyCatalogEntry(
      id = meta.id,
      title = meta.title,
      tags = List("用户"),
      risk = "—",
      summary = if meta.summary.nonEmpty then meta.summary
      else "用户自建策略。在源码 Tab 编辑 .sc，或通过「与 AI 对话改稿」协助编写。",
      interpretation =
        "用户自建策略。\n\n可在源码 Tab 直接编辑脚本，或跳转控制台对话让 Agent 读取、校验并 propose 改稿。",
      spec = StrategySpec(name = meta.title, selection = None, timing = None, source = "user"),
      defaultPool = "watchlist",
    )

  private def loadIndex(dataRoot: Path): UserStrategyIndex =
    val path = indexPath(dataRoot)
    if !Files.exists(path) then UserStrategyIndex(Nil)
    else
      decode[UserStrategyIndex](Files.readString(path)) match
        case Right(idx) => idx
        case Left(_)    => UserStrategyIndex(Nil)
