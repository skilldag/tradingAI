package crquant.actions

import crquant.data.{AShareCostConfig, DataHub}
import crquant.research.{AgentLink, ResearchStore, RunParams}
import crquant.selection.{PoolSource, PortfolioBacktest, PortfolioUniverse, SelectionRunner}
import java.nio.file.{Files, Path, StandardCopyOption}
import java.time.{LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter
import scala.io.Source
import scala.util.Using

final class QuantActions(val root: Path, private val store: PendingStore):

  def pendingList: List[PendingAction] = store.list()

  def poolStatusJson: String = QuantActions.poolStatusJson(root)

  def propose(kind: PendingKind, payload: Map[String, String], summary: String): PendingAction =
    store.add(kind, summary, payload)

  def executePending(id: String, agentLink: Option[AgentLink] = None): ActionResult =
    store.get(id) match
      case None => ActionResult(false, "待确认已过期（可能服务重启过），请重新点「运行选股排名」")
      case Some(p) =>
        val r = p.kind match
          case PendingKind.InitPool      => QuantActions.initPool(root)
          case PendingKind.SaveWatchlist =>
            QuantActions.saveWatchlist(root, p.payload.getOrElse("lines", ""))
          case PendingKind.Scan =>
            val topK     = p.payload.getOrElse("topK", "5").toIntOption.getOrElse(5)
            val asOf     = p.payload.getOrElse("asOf", "")
            val pool     = p.payload.getOrElse("pool", "watchlist")
            val lookback = p.payload.getOrElse("lookbackDays", "20").toIntOption.getOrElse(20)
            val factorId = p.payload.getOrElse("factorId", "momentum")
            QuantActions.runScan(root, topK, asOf, pool, lookback, factorId, agentLink)
          case PendingKind.SaveStrategyScript =>
            val sid    = p.payload.getOrElse("strategyId", "")
            val source = p.payload.getOrElse("source", "")
            crquant.script.StrategySourceStore.write(root, sid, source) match
              case Left(err) => ActionResult(false, err)
              case Right(_)  => ActionResult(true, s"已保存策略脚本 $sid")
          case PendingKind.CreateUserStrategy =>
            val sid    = p.payload.getOrElse("strategyId", "")
            val title  = p.payload.getOrElse("title", sid)
            val source = p.payload.get("source").filter(_.nonEmpty)
            crquant.script.UserStrategyStore.create(
              root.resolve("data"),
              title,
              source = source,
              id = Some(sid),
            ) match
              case Left(err) => ActionResult(false, err)
              case Right(_)  => ActionResult(true, s"已创建用户策略 $sid")
        store.remove(id)
        r

  def runImmediate(
      action: String,
      topK: Int,
      symbol: String,
      asOf: String,
      pool: String = "watchlist",
      lookback: Int = 20,
      factorId: String = "momentum",
      agentLink: Option[AgentLink] = None,
  ): ActionResult =
    action match
      case "portfolio_backtest" | "backtest" =>
        val poolArg = if pool.isBlank then "watchlist" else pool.trim
        QuantActions.runPortfolioBacktest(root, topK, poolArg, lookback = lookback, factorId = factorId, agentLink = agentLink)
      case "single_backtest" | "mybacktest" =>
        QuantActions.runMill(root, Seq("crquant.runMain", "examples.MyCsvBacktest", symbol))
      case other => ActionResult(false, s"unknown immediate action: $other")

object QuantActions:

  def poolStatusJson(root: Path): String =
    val hub  = DataHub.tryLoad(root.resolve("data"))
    val pool = readWatchlist(root).map { sym =>
      val ready = hub.exists(_.exists(sym))
      s"""{"symbol":"$sym","ready":$ready}"""
    }
    s"""{"pool":[${pool.mkString(",")}]}"""

  def initPool(root: Path): ActionResult =
    val uni  = root.resolve("data/universe")
    val dest = uni.resolve("watchlist.txt")
    val tpl  = root.resolve("scripts/template-watchlist.txt")
    Files.createDirectories(uni)
    if !Files.exists(dest) && Files.exists(tpl) then
      Files.copy(tpl, dest, StandardCopyOption.REPLACE_EXISTING)
      ActionResult(true, s"已写入 $dest")
    else ActionResult(true, s"已存在 $dest")

  def saveWatchlist(root: Path, lines: String): ActionResult =
    val uni  = root.resolve("data/universe")
    val dest = uni.resolve("watchlist.txt")
    Files.createDirectories(uni)
    Files.writeString(dest, lines.stripTrailing() + "\n")
    ActionResult(true, s"已写入 $dest")

  def watchlistCoverageJson(root: Path): ActionResult =
    val syms = readWatchlist(root)
    if syms.isEmpty then ActionResult(false, "watchlist 为空，先初始化股票池")
    else
      val hub   = try DataHub.load(root.resolve("data"))
      catch case e: Exception => return ActionResult(false, e.getMessage)
      val ready = syms.filter(hub.exists)
      val miss  = syms.filterNot(hub.exists)
      val msg   =
        if miss.isEmpty then s"watchlist ${ready.size} 只均在 Qlib 可读"
        else s"可读 ${ready.size}/${syms.size}，缺失: ${miss.mkString(", ")}"
      ActionResult(miss.isEmpty || ready.nonEmpty, msg)

  def runScan(
      root: Path,
      topK: Int,
      asOf: String,
      pool: String = "watchlist",
      lookback: Int = 20,
      factorId: String = "momentum",
      agentLink: Option[AgentLink] = None,
  ): ActionResult =
    try
      val wlPath   = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val Ymd      = DateTimeFormatter.ofPattern("yyyyMMdd")
      val asOfInst =
        if asOf.nonEmpty then Some(LocalDate.parse(asOf, Ymd).atStartOfDay(ZoneOffset.UTC).toInstant)
        else None
      val source = PoolSource.fromString(pool, wlPath)
      val fid    = normalizeFactorId(factorId)
      val result = SelectionRunner.runSource(source, asOfInst, topK, lookback, fid, dataRoot = dataRoot)
      val out    = SelectionRunner.selectionCsvPath(result, dataRoot)
      SelectionRunner.writeCsv(result, out)
      val params = RunParams(
        pool = PoolSource.label(source),
        topK = topK,
        lookbackDays = lookback,
        factorId = fid,
        asOf = asOf,
      )
      val run = ResearchStore.appendScan(dataRoot, params, out, agentLink = agentLink)
      val poolLabel = PoolSource.label(source)
      ActionResult(true, s"pool=$poolLabel csv: $out\nresearch run: ${run.id}")
    catch
      case e: Exception => ActionResult(false, e.getMessage)

  def runPortfolioBacktest(
      root: Path,
      topK: Int,
      pool: String,
      lookback: Int = 20,
      factorId: String = "momentum",
      agentLink: Option[AgentLink] = None,
      projectTitle: String = "",
  ): ActionResult =
    try
      val wlPath   = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val source   = PoolSource.fromString(pool, wlPath)
      val loaded   = PortfolioUniverse.load(source, dataRoot)
      require(loaded.feeds.size >= 2, s"need >= 2 symbols with qlib data, got ${loaded.feeds.size}")
      val cost  = AShareCostConfig.loadFromMeta(dataRoot)
      val fid   = normalizeFactorId(factorId)
      val res   = PortfolioBacktest.run(
        loaded.feeds,
        topK = topK,
        lookback = lookback,
        factorId = fid,
        cost = cost,
        universeOn = loaded.universeOn,
      )
      val params = RunParams(
        pool = loaded.label,
        topK = topK,
        lookbackDays = lookback,
        factorId = fid,
      )
      val run = ResearchStore.appendBacktest(
        dataRoot,
        params,
        res,
        res.equityTimes,
        trades = res.trades,
        agentLink = agentLink,
        projectTitle = projectTitle,
      )
      val tr = res.stats.totalReturn * 100
      val sh = res.stats.sharpeRatio
      val dd = res.stats.maxDrawdown * 100
      val out =
        s"""pool=${loaded.label} symbols=${loaded.feeds.size}
           |rebalances=${res.rebalanceLog.size} trades=${res.stats.tradeCount}
           |total ret: ${tr.formatted("%.2f")}%
           |sharpe: ${sh.formatted("%.4f")}
           |max dd: ${dd.formatted("%.2f")}%
           |research run: ${run.id}""".stripMargin
      ActionResult(true, out)
    catch
      case e: Exception => ActionResult(false, e.getMessage)

  private def normalizeFactorId(factorId: String): String =
    if factorId.trim.isEmpty then "momentum" else factorId.trim

  def readWatchlist(root: Path): Seq[String] =
    val path =
      if Files.exists(root.resolve("data/universe/watchlist.txt")) then
        root.resolve("data/universe/watchlist.txt")
      else root.resolve("scripts/template-watchlist.txt")
    if !Files.exists(path) then Seq.empty
    else
      Files.readString(path).linesIterator
        .map(_.takeWhile(_ != '#').trim)
        .filter(_.nonEmpty)
        .toSeq

  def scanArgs(topK: Int, asOf: String): Seq[String] =
    val base = Seq("crquant.runMain", "examples.StockSelectionScan", topK.toString)
    if asOf.nonEmpty then base :+ asOf else base

  def runMill(root: Path, args: Seq[String]): ActionResult =
    val mill = if Files.exists(root.resolve("mill")) then "./mill" else "mill"
    runProcess(root, mill, args*)

  def runProcess(root: Path, command: String, args: String*): ActionResult =
    try
      val pb = ProcessBuilder((command +: args)*)
        .directory(root.toFile)
        .redirectErrorStream(true)
      val p    = pb.start()
      val out  = Using.resource(Source.fromInputStream(p.getInputStream))(_.mkString).trim
      val code = p.waitFor()
      ActionResult(code == 0, if out.nonEmpty then out else s"exit=$code")
    catch
      case e: Exception => ActionResult(false, e.getMessage)
