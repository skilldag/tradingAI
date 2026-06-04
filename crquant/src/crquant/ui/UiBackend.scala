package crquant.ui

import crquant.actions.*
import crquant.workshop.{EngineRegistry, StrategyCompiler, StrategyTemplates, WorkshopJson}
import java.nio.file.{Files, Path}

object UiBackend:

  private val store = new PendingStore()

  def actions(root: Path): QuantActions = new QuantActions(root, store)

  def stateJson(root: Path): String =
    val data    = root.resolve("data")
    val pool    = QuantActions.readWatchlist(root).map { sym =>
      val has = Files.exists(data.resolve(s"daily/qfq/$sym.csv"))
      s"""{"symbol":"$sym","hasQfq":$has}"""
    }
    val sel     = latestSelectionJson(root)
    val pending = store.list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
    s"""{"dataRoot":"${UiJson.esc(data.toString)}","pool":[${pool.mkString(",")}],"latestSelection":$sel,"pending":[${pending.mkString(",")}],"pendingCount":${pending.size}}"""

  def runAction(root: Path, body: String): String =
    val action = UiJson.field(body, "action").getOrElse("")
    val topK   = UiJson.field(body, "topK").flatMap(_.toIntOption).getOrElse(5)
    val symbol = UiJson.field(body, "symbol").getOrElse("000001")
    val asOf   = UiJson.field(body, "asOf").getOrElse("")
    val qa     = actions(root)
    action match
      case "init_pool" =>
        val p = qa.propose(PendingKind.InitPool, Map.empty, "初始化股票池")
        pendingJson(p)
      case "fetch" =>
        val p = qa.propose(PendingKind.FetchQfq, Map("symbol" -> symbol), s"拉取 $symbol qfq")
        pendingJson(p)
      case "scan" =>
        val p = qa.propose(PendingKind.Scan, Map("topK" -> topK.toString, "asOf" -> asOf), s"选股 Top$topK")
        pendingJson(p)
      case "backtest" | "mybacktest" =>
        resultJson(qa.runImmediate(action, topK, symbol, asOf))
      case other =>
        resultJson(ActionResult(false, s"未知 action: $other"))

  def confirm(root: Path, pendingId: String): String =
    resultJson(actions(root).executePending(pendingId))

  def reject(pendingId: String): String =
    val ok = store.remove(pendingId)
    s"""{"ok":$ok}"""

  def pendingListJson: String =
    val items = store.list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
    s"""{"items":[${items.mkString(",")}]}"""

  def workshopCapabilitiesJson: String =
    val caps = EngineRegistry.capabilitiesJson.stripSuffix("}")
    val tpl  = StrategyTemplates.templatesJson.stripPrefix("{").stripSuffix("}")
    s"$caps,$tpl}"

  def workshopValidateJson(root: Path, body: String): String =
    WorkshopJson.parseSpec(body) match
      case Left(msg) => s"""{"ok":false,"error":"${UiJson.esc(msg)}"}"""
      case Right(spec) =>
        val out = StrategyCompiler.compileJson(spec, WorkshopJson.poolFromRoot(root))
        s"""{"ok":true,"result":$out}"""

  private def pendingJson(p: PendingAction): String =
    s"""{"ok":true,"pending":true,"pendingId":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}","output":"待确认: ${UiJson.esc(p.summary)}"}"""

  private def resultJson(r: ActionResult): String =
    s"""{"ok":${r.ok},"output":"${UiJson.esc(r.output)}"}"""

  private def latestSelectionJson(root: Path): String =
    val uni = root.resolve("data/universe")
    if !Files.isDirectory(uni) then "null"
    else
      val files =
        Files.list(uni).toArray.map(_.asInstanceOf[Path]).filter(_.getFileName.toString.startsWith("selection_"))
      if files.isEmpty then "null"
      else
        val latest = files.maxBy(_.getFileName.toString)
        val lines  = Files.readAllLines(latest).toArray.map(_.toString).toSeq
        if lines.size <= 1 then "null"
        else
          val rows    = lines.tail.flatMap(parseCsvRow)
          val factor  = rows.headOption.flatMap(_._4).getOrElse("")
          val rowJson = rows.map { (rk, sym, sc, _) =>
            s"""{"rank":"${UiJson.esc(rk)}","symbol":"${UiJson.esc(sym)}","score":"${UiJson.esc(sc)}"}"""
          }
          s"""{"file":"${UiJson.esc(latest.toString)}","factor":"${UiJson.esc(factor)}","rows":[${rowJson.mkString(",")}]}"""

  private def parseCsvRow(line: String): Option[(String, String, String, Option[String])] =
    val p = line.split(",", -1)
    if p.length < 3 then None
    else Some((p(0), p(1), p(2), p.lift(3)))
