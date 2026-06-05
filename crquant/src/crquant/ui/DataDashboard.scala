package crquant.ui

import crquant.actions.QuantActions
import crquant.data.DataHub
import crquant.data.qlib.{QlibBinReader, QlibDataIndex, QlibSymbols}
import java.nio.file.{Files, Path}

/** 数据总览：Qlib 源 + watchlist 覆盖 */
object DataDashboard:

  def json(root: Path): String =
    val dataRoot = root.resolve("data")
    val wl       = QuantActions.readWatchlist(root)
    val hubOpt   = DataHub.tryLoad(dataRoot)
    val qlibRoot = hubOpt.map(_.qlibRoot).getOrElse(QlibDataIndex.resolveRoot())
    val ready    = hubOpt.map(h => wl.count(h.exists)).getOrElse(0)
    val snap     = QlibDataIndex.scan(qlibRoot, ready)
    val pool     = wl.map(rowJson(qlibRoot, hubOpt, _))
    val cfg      = hubOpt.map(h => s""""${UiJson.esc(h.qlibRoot.toString)}"""").getOrElse("null")
    s"""{
  "qlib":${qlibJson(snap)},
  "config":{"dataRoot":"${UiJson.esc(dataRoot.toString)}","qlibRoot":$cfg,"watchlistSize":${wl.size},"watchlistReady":$ready},
  "watchlist":[${pool.mkString(",")}]
}"""

  private def qlibJson(s: QlibDataIndex.Snapshot): String =
    val idx  = s.indexes.map { case (n, c) => s"""{"name":"${UiJson.esc(n)}","rows":$c}""" }.mkString(",")
    val fld  = s.fields.map(f => s""""${UiJson.esc(f)}"""").mkString(",")
    val cats = s.categories.map(categoryJson).mkString(",")
    s"""{"available":${s.available},"path":"${UiJson.esc(s.path)}","calendarStart":"${UiJson.esc(s.calendarStart.getOrElse(""))}","calendarEnd":"${UiJson.esc(s.calendarEnd.getOrElse(""))}","calendarDays":${s.calendarDays},"calendarFutureDays":${s.calendarFutureDays},"featureSymbols":${s.featureSymbols},"indexes":[$idx],"fields":[$fld],"categories":[$cats]}"""

  private def categoryJson(c: QlibDataIndex.DataCategory): String =
    s"""{"id":"${UiJson.esc(c.id)}","name":"${UiJson.esc(c.name)}","status":"${UiJson.esc(c.status)}","qlibCount":${c.qlibCount},"qlibUnit":"${UiJson.esc(c.qlibUnit)}","qlibDetail":"${UiJson.esc(c.qlibDetail)}","crquantCount":${c.crquantCount},"crquantUnit":"${UiJson.esc(c.crquantUnit)}","crquantDetail":"${UiJson.esc(c.crquantDetail)}"}"""

  private def rowJson(qlibRoot: Path, hubOpt: Option[DataHub], sym: String): String =
    val inQlib = QlibSymbols.exists(qlibRoot, sym)
    val ready  = hubOpt.exists(_.exists(sym))
    val meta   = if inQlib then QlibBinReader.readSymbolMeta(qlibRoot, sym) else None
    val bars   = meta.map(_.bars).getOrElse(0)
    val start  = meta.map(_.startDate).getOrElse("")
    val end    = meta.map(_.endDate).getOrElse("")
    val last   = meta.map(_.lastClose).getOrElse(0.0)
    s"""{"symbol":"${UiJson.esc(sym)}","inQlib":$inQlib,"ready":$ready,"bars":$bars,"start":"${UiJson.esc(start)}","end":"${UiJson.esc(end)}","lastClose":$last}"""
