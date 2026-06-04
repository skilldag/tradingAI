package examples

import crquant.data.tushare.TushareProBarFetcher
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Tushare `pro_bar` 前复权 → `data/daily/qfq/{symbol}.csv`（需 2000+ 积分） */
object FetchTushareQfq:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def main(args: Array[String]): Unit =
    val symbol    = args.headOption.getOrElse("000001")
    val startDate = args.lift(1).getOrElse("20200101")
    val endDate   = args.lift(2).getOrElse(LocalDate.now().format(Ymd))

    val series = TushareProBarFetcher.fetchQfq(symbol, startDate, endDate)
    println("=== crquant: FetchTushareQfq ===")
    println(f"symbol: $symbol  bars: ${series.length}")
    println(s"回测: mill crquant.runMain examples.MyCsvBacktest $symbol")
