package crquant.script

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import java.security.MessageDigest

enum SourceKind:
  case Scala, Crq

/** 策略脚本读写：内置模板 + 用户副本（优先 .sc） */
object StrategySourceStore:

  private val BuiltinIds = Set("momentum_top10", "momentum_sma")

  def strategiesDir(dataRoot: Path): Path = dataRoot.resolve("strategies")

  def userPathSc(dataRoot: Path, id: String): Path = strategiesDir(dataRoot).resolve(s"$id.sc")

  def userPathCrq(dataRoot: Path, id: String): Path = strategiesDir(dataRoot).resolve(s"$id.crq")

  def metaPath(dataRoot: Path): Path = strategiesDir(dataRoot).resolve(".meta.json")

  def read(root: Path, id: String): Either[String, (String, SourceKind)] =
    val dataRoot = root.resolve("data")
    val userSc   = userPathSc(dataRoot, id)
    val userCrq  = userPathCrq(dataRoot, id)
    if Files.exists(userSc) then Right((Files.readString(userSc), SourceKind.Scala))
    else if Files.exists(userCrq) then Right((Files.readString(userCrq), SourceKind.Crq))
    else
      builtinSc(id).map(s => (s, SourceKind.Scala)).orElse(builtinCrq(id).map(s => (s, SourceKind.Crq)))
        .toRight(s"unknown strategy script: $id")

  def readText(root: Path, id: String): Either[String, String] =
    read(root, id).map(_._1)

  def write(root: Path, id: String, source: String): Either[String, Unit] =
    if !BuiltinIds.contains(id) then Left(s"unknown strategy id: $id")
    else
      val dataRoot = root.resolve("data")
      Files.createDirectories(strategiesDir(dataRoot))
      val path = if detectKind(source) == SourceKind.Scala then userPathSc(dataRoot, id)
                 else userPathCrq(dataRoot, id)
      Files.writeString(path, source)
      Right(())

  def detectKind(source: String): SourceKind =
    val s = source.trim
    if s.contains("StrategyContext") || s.contains("StrategyLifecycle") || s.contains("crquant.sdk") then
      SourceKind.Scala
    else SourceKind.Crq

  def hash(source: String): String =
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes  = digest.digest(source.getBytes(StandardCharsets.UTF_8))
    "sha256:" + bytes.map(b => f"$b%02x").mkString

  def resetToBuiltin(root: Path, id: String): Either[String, String] =
    for
      src <- builtinSc(id).orElse(builtinCrq(id)).toRight(s"unknown strategy script: $id")
      _   <- write(root, id, src)
    yield src

  def builtinCrq(id: String): Option[String] = resourceText(s"/strategies/$id.crq")

  def builtinSc(id: String): Option[String] = resourceText(s"/strategies/$id.sc")

  def builtin(id: String): Option[String] =
    builtinSc(id).orElse(builtinCrq(id))

  private def resourceText(path: String): Option[String] =
    Option(getClass.getResourceAsStream(path)).map { stream =>
      try stream.readAllBytes().map(_.toChar).mkString
      finally stream.close()
    }
