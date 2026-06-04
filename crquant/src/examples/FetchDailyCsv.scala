package examples

import crquant.data.aktools.AktoolsFetcher
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 从 AKTools 拉 A 股日线并写入 `data/{symbol}_daily.csv` */
object FetchDailyCsv:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def defaultEndDate: String = LocalDate.now().format(Ymd)

  def main(args: Array[String]): Unit =
    val symbol    = args.headOption.getOrElse("000001")
    val startDate = args.lift(1).getOrElse("20200101")
    val endDate   = args.lift(2).getOrElse(defaultEndDate)

    val series = AktoolsFetcher.fetchDaily(symbol, startDate, endDate)
    val path   = AktoolsFetcher.defaultCachePath(symbol)

    println("=== crquant: FetchDailyCsv ===")
    println(f"symbol: $symbol  range: $startDate .. $endDate")
    println(f"bars:   ${series.length}")
    println(f"csv:    $path")
    println("回测: mill crquant.runMain examples.MyCsvBacktest")
