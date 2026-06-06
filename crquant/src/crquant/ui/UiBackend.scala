package crquant.ui

import crquant.actions.*
import crquant.workshop.{EngineRegistry, StrategyCompiler, StrategyTemplates, WorkshopJson}
import java.nio.file.{Files, Path}

object UiBackend:

  private var storeRef: Option[(Path, PendingStore)] = None

  private def store(root: Path): PendingStore =
    storeRef match
      case Some((r, s)) if r == root => s
      case _ =>
        val path = root.resolve("data/universe/pending.json")
        val s    = new PendingStore(persistPath = Some(path))
        storeRef = Some((root, s))
        s

  def actions(root: Path): QuantActions = new QuantActions(root, store(root))

  def stateJson(root: Path): String =
    val data    = root.resolve("data")
    val hub     = crquant.data.DataHub.tryLoad(data)
    val pool    = QuantActions.readWatchlist(root).map { sym =>
      val ready = hub.exists(_.exists(sym))
      s"""{"symbol":"$sym","ready":$ready}"""
    }
    val sel     = latestSelectionJson(root)
    val pending = store(root).list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
    s"""{"dataRoot":"${UiJson.esc(data.toString)}","pool":[${pool.mkString(",")}],"latestSelection":$sel,"pending":[${pending.mkString(",")}],"pendingCount":${pending.size}}"""

  def runAction(root: Path, body: String): String =
    val action   = UiJson.field(body, "action").getOrElse("")
    val topK     = UiJson.intField(body, "topK").getOrElse(5)
    val lookback = UiJson.intField(body, "lookbackDays").getOrElse(20)
    val factorId = UiJson.field(body, "factorId").getOrElse("momentum")
    val symbol   = UiJson.field(body, "symbol").getOrElse("000001")
    val asOf     = UiJson.field(body, "asOf").getOrElse("")
    val pool     = UiJson.field(body, "pool").getOrElse("watchlist")
    val qa       = actions(root)
    action match
      case "init_pool" =>
        val p = qa.propose(PendingKind.InitPool, Map.empty, "初始化股票池")
        pendingJson(p)
      case "check_data" =>
        resultJson(QuantActions.watchlistCoverageJson(root))
      case "scan" =>
        val poolLabel = if pool.isBlank then "watchlist" else pool.trim
        val p = qa.propose(
          PendingKind.Scan,
          Map(
            "topK" -> topK.toString,
            "asOf" -> asOf,
            "pool" -> poolLabel,
            "lookbackDays" -> lookback.toString,
            "factorId"     -> factorId,
          ),
          s"选股 Top$topK lb$lookback ($poolLabel)",
        )
        pendingJson(p)
      case "backtest" | "mybacktest" =>
        val link = if action == "backtest" then ResearchBackend.currentAgentLink else None
        resultJson(qa.runImmediate(action, topK, symbol, asOf, pool, lookback, factorId, link))
      case other =>
        resultJson(ActionResult(false, s"未知 action: $other"))

  def confirm(root: Path, pendingId: String): String =
    resultJson(actions(root).executePending(pendingId, ResearchBackend.currentAgentLink))

  def reject(root: Path, pendingId: String): String =
    val ok = store(root).remove(pendingId)
    s"""{"ok":$ok}"""

  def pendingListJson(root: Path): String =
    val items = store(root).list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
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
