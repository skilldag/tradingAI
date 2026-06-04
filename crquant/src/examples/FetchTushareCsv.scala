package examples

import crquant.data.{AdjustKind, DataCatalog}
import crquant.data.tushare.TushareFetcher
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Tushare Pro 拉 A 股非复权日线 → `data/daily/raw/{symbol}.csv` */
object FetchTushareCsv:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def defaultEndDate: String = LocalDate.now().format(Ymd)

  def main(args: Array[String]): Unit =
    val symbol    = args.headOption.getOrElse("000001")
    val startDate = args.lift(1).getOrElse("20200101")
    val endDate   = args.lift(2).getOrElse(defaultEndDate)

    val series = TushareFetcher.fetchDaily(symbol, startDate, endDate)
    val path   = TushareFetcher.defaultCachePath(symbol, AdjustKind.Raw)
    val manifest = DataCatalog.defaultDataRoot.resolve("manifest.json")

    println("=== crquant: FetchTushareCsv ===")
    println(f"symbol: $symbol  range: $startDate .. $endDate  adjust: raw")
    println(f"bars:   ${series.length}")
    println(f"csv:    $path")
    println(f"manifest: $manifest")
    println(f"qfq 回测需前复权: ./scripts/fetch-daily-curl.sh $symbol 或 FetchTushareQfq（2000+ 分）")
