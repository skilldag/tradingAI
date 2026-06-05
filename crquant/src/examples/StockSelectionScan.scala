package examples

import crquant.selection.{PoolSource, SelectionRunner}
import java.nio.file.Path
import java.time.{LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter

/** 横截面动量选股扫描 → `data/universe/selection_YYYYMMDD.csv` */
object StockSelectionScan:

  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def main(args: Array[String]): Unit =
    val topK   = args.headOption.flatMap(_.toIntOption).getOrElse(5)
    val asOf   = args.lift(1).map(d => LocalDate.parse(d, Ymd).atStartOfDay(ZoneOffset.UTC).toInstant)
    val pool   = args.lift(2).getOrElse("watchlist")
    val wlPath = Path.of("data/universe/watchlist.txt")
    val source = PoolSource.fromString(pool, wlPath)

    val result = SelectionRunner.runSource(source, asOf, topK, lookback = 20, dataRoot = crquant.data.DataHub.defaultDataRoot)
    val out    = SelectionRunner.selectionCsvPath(result)
    SelectionRunner.writeCsv(result, out)

    println("=== crquant: StockSelectionScan ===")
    println(f"pool:   ${PoolSource.label(source)}")
    println(f"asOf:   ${result.asOf}")
    println(f"factor: ${result.factorName}")
    println(f"topK:   $topK")
    result.top.foreach { sym =>
      result.ranked.find(_.symbol == sym).foreach { e =>
        println(f"  $sym  score=${e.score}%.4f")
      }
    }
    if result.skipped.nonEmpty then println(s"skipped (no qlib): ${result.skipped.size} symbols")
    println(f"csv: $out")
