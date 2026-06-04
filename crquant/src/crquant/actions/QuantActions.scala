package crquant.actions

import crquant.selection.SelectionRunner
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

  def executePending(id: String): ActionResult =
    store.get(id) match
      case None => ActionResult(false, s"unknown pending: $id")
      case Some(p) =>
        val r = p.kind match
          case PendingKind.InitPool      => QuantActions.initPool(root)
          case PendingKind.SaveWatchlist =>
            QuantActions.saveWatchlist(root, p.payload.getOrElse("lines", ""))
          case PendingKind.FetchQfq =>
            QuantActions.fetchQfq(root, p.payload.getOrElse("symbol", "000001"))
          case PendingKind.Scan =>
            val topK = p.payload.getOrElse("topK", "5").toIntOption.getOrElse(5)
            val asOf = p.payload.getOrElse("asOf", "")
            QuantActions.runScan(root, topK, asOf)
        store.remove(id)
        r

  def runImmediate(action: String, topK: Int, symbol: String, asOf: String): ActionResult =
    action match
      case "portfolio_backtest" | "backtest" =>
        QuantActions.runMill(root, Seq("crquant.runMain", "examples.StockSelectionBacktest", topK.toString))
      case "single_backtest" | "mybacktest" =>
        QuantActions.runMill(root, Seq("crquant.runMain", "examples.MyCsvBacktest", symbol))
      case other => ActionResult(false, s"unknown immediate action: $other")

object QuantActions:

  def poolStatusJson(root: Path): String =
    val data = root.resolve("data")
    val pool = readWatchlist(root).map { sym =>
      val has = Files.exists(data.resolve(s"daily/qfq/$sym.csv"))
      s"""{"symbol":"$sym","hasQfq":$has}"""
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

  def fetchQfq(root: Path, symbol: String): ActionResult =
    val sh = root.resolve("scripts/fetch-daily-curl.sh").toString
    if !Files.exists(root.resolve("scripts/fetch-daily-curl.sh")) then
      ActionResult(false, s"missing script: $sh")
    else runProcess(root, "bash", sh, symbol)

  def runScan(root: Path, topK: Int, asOf: String): ActionResult =
    try
      val wlPath = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val Ymd    = DateTimeFormatter.ofPattern("yyyyMMdd")
      val asOfInst =
        if asOf.nonEmpty then Some(LocalDate.parse(asOf, Ymd).atStartOfDay(ZoneOffset.UTC).toInstant)
        else None
      val result = SelectionRunner.run(wlPath, asOfInst, topK, dataRoot = dataRoot)
      val out    = SelectionRunner.selectionCsvPath(result, dataRoot)
      SelectionRunner.writeCsv(result, out)
      ActionResult(true, s"csv: $out")
    catch
      case e: Exception => ActionResult(false, e.getMessage)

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
