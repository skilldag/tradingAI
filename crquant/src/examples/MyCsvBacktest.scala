package examples

import crquant.backtest.*
import crquant.backtest.strategies.SmaCross
import crquant.data.*
import crquant.data.quality.DataQuality

/** 从 `data/daily/qfq/` 读 CSV 回测（不访问网络） */
object MyCsvBacktest:
  def main(args: Array[String]): Unit =
    val symbol = args.headOption.getOrElse("000001")
    val cat    = DataCatalog.load()
    val adjust = AdjustKind.Qfq
    val path   = cat.resolvePath(symbol, adjust)
    if !java.nio.file.Files.exists(path) then
      System.err.println(s"缺少前复权数据: $path")
      System.err.println(s"  东财: ./scripts/fetch-daily-curl.sh $symbol")
      System.err.println(s"  或积分 2000+: mill crquant.runMain examples.FetchTushareQfq $symbol")
      System.exit(1)
    val data = DataQuality.check(cat.loadSeries(symbol, adjust))
    runBacktest(data)

  def runBacktest(data: TimeSeries): Unit =
    val cost = AShareCostConfig.loadFromMeta(DataCatalog.defaultDataRoot)
    val res  = Cerebro.run(
      data,
      SmaCross(fastPeriod = 5, slowPeriod = 20, size = 100),
      useAShareRules = true,
      cost = Some(cost)
    )

    println("=== crquant: MyCsvBacktest (qfq CSV) ===")
    println(f"symbol:     ${data.symbol}")
    println(f"bars:       ${data.length}")
    println(f"trades:     ${res.stats.tradeCount}")
    println(f"total ret:  ${res.stats.totalReturn * 100}%.2f%%")
    println(f"sharpe:     ${res.stats.sharpeRatio}%.4f")
    println(f"final eq:   ${res.equityCurve.last}%.2f")
