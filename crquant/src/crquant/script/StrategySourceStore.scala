package crquant.script

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import java.security.MessageDigest

/** 策略脚本读写：内置 .sc 模板 + 用户副本 */
object StrategySourceStore:

  private val BuiltinIds = Set("momentum_top10", "momentum_sma")

  def strategiesDir(dataRoot: Path): Path = dataRoot.resolve("strategies")

  def userPath(dataRoot: Path, id: String): Path = strategiesDir(dataRoot).resolve(s"$id.sc")

  def metaPath(dataRoot: Path): Path = strategiesDir(dataRoot).resolve(".meta.json")

  def knownIds(root: Path): Set[String] =
    val dataRoot = root.resolve("data")
    BuiltinIds ++ UserStrategyStore.listIds(dataRoot)

  def read(root: Path, id: String): Either[String, String] =
    val dataRoot = root.resolve("data")
    val userSc   = userPath(dataRoot, id)
    if Files.exists(userSc) then Right(Files.readString(userSc))
    else builtinSc(id).toRight(s"unknown strategy script: $id")

  def readText(root: Path, id: String): Either[String, String] = read(root, id)

  def write(root: Path, id: String, source: String): Either[String, Unit] =
    if !knownIds(root).contains(id) then Left(s"unknown strategy id: $id")
    else if !isScalaSource(source) then Left("策略脚本须为 Scala SDK（.sc），需 import crquant.sdk")
    else
      val dataRoot = root.resolve("data")
      Files.createDirectories(strategiesDir(dataRoot))
      Files.writeString(userPath(dataRoot, id), source)
      Right(())

  def isScalaSource(source: String): Boolean =
    val s = source.trim
    s.contains("StrategyContext") || s.contains("StrategyLifecycle") || s.contains("crquant.sdk")

  def hash(source: String): String =
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes  = digest.digest(source.getBytes(StandardCharsets.UTF_8))
    "sha256:" + bytes.map(b => f"$b%02x").mkString

  def resetToBuiltin(root: Path, id: String): Either[String, String] =
    for
      src <- builtinSc(id).toRight(s"unknown strategy script: $id")
      _   <- write(root, id, src)
    yield src

  def resetToStarter(root: Path, id: String): Either[String, String] =
    val src = starterText()
    write(root, id, src).map(_ => src)

  def starterText(): String =
    resourceText("/strategies/_starter.sc").getOrElse(
      """import crquant.sdk._
        |
        |object Strategy extends StrategyLifecycle:
        |  override def initialize(ctx: StrategyContext): Unit =
        |    ctx.params.pool = "watchlist"
        |    ctx.params.topK = 5
        |    ctx.params.lookback = 20
        |    ctx.params.rebalance = "monthly_first"
        |    ctx.config.commission = Commission.aShareDefault
        |
        |  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
        |    if !D.isRebalanceDay(ctx) then return
        |    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
        |    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
        |""".stripMargin
    )

  def builtinSc(id: String): Option[String] = resourceText(s"/strategies/$id.sc")

  def builtin(id: String): Option[String] = builtinSc(id)

  private def resourceText(path: String): Option[String] =
    Option(getClass.getResourceAsStream(path)).map { stream =>
      try new String(stream.readAllBytes(), StandardCharsets.UTF_8)
      finally stream.close()
    }
