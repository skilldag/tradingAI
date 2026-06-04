package crquant.selection

import crquant.data.{AdjustKind, DataCatalog, TimeSeries}
import java.nio.file.{Files, Path}
import java.time.{Instant, ZoneOffset}
import java.time.format.DateTimeFormatter

object SelectionRunner:

  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def run(
      universePath: Path,
      asOf: Option[Instant] = None,
      topK: Int = 5,
      lookback: Int = 20,
      dataRoot: Path = DataCatalog.defaultDataRoot
  ): RankResult =
    val uni    = Universe.load(universePath, dataRoot)
    val factor = MomentumFactor(lookback)
    val feeds  = DataCatalog.load(dataRoot).loadMany(uni.symbols, AdjustKind.Qfq)
    require(feeds.nonEmpty, s"no qfq data for watchlist symbols in $dataRoot")
    val asOfInst = asOf.getOrElse(latestCommonDate(feeds))
    val scores = feeds.flatMap { case (sym, ts) => factor.score(ts, asOfInst).map(sym -> _) }
    CrossSectionRank.rank(scores, topK, asOfInst, uni.skipped, factor.name)

  def writeCsv(result: RankResult, out: Path): Unit =
    val parent = out.getParent
    if parent != null then Files.createDirectories(parent)
    val header = "rank,symbol,score,factor"
    val lines  = result.ranked.map { case (sym, sc, rk) => s"$rk,$sym,$sc,${result.factorName}" }
    Files.writeString(out, (header +: lines).mkString("\n") + "\n")

  def selectionCsvPath(result: RankResult, dataRoot: Path = DataCatalog.defaultDataRoot): Path =
    val ymd = Ymd.format(result.asOf.atZone(ZoneOffset.UTC).toLocalDate)
    dataRoot.resolve(s"universe/selection_$ymd.csv")

  private def latestCommonDate(feeds: Map[String, TimeSeries]): Instant =
    feeds.values.map(_.bars.last.time).minBy(_.toEpochMilli)
