package examples

import crquant.backtest.*
import crquant.backtest.strategies.SmaCross
import crquant.data.*
import crquant.data.quality.DataQuality

/** 从 Qlib bin 直读回测（不访问网络） */
object MyCsvBacktest:
  def main(args: Array[String]): Unit =
    val symbol = args.headOption.getOrElse("000001")
    val hub    = DataHub.load()
    if !hub.exists(symbol) then
      System.err.println(s"Qlib 无此标的: $symbol (root=${hub.qlibRoot})")
      System.err.println("  请检查 QLIB_DATA_ROOT 与 watchlist")
      System.exit(1)
    val data = DataQuality.check(hub.bars(symbol))
    runBacktest(data)

  def runBacktest(data: TimeSeries): Unit =
    val cost = AShareCostConfig.loadFromMeta(DataHub.defaultDataRoot)
    val res  = Cerebro.run(
      data,
      SmaCross(fastPeriod = 5, slowPeriod = 20, size = 100),
      useAShareRules = true,
      cost = Some(cost)
    )

    println("=== crquant: MyCsvBacktest (qlib bin) ===")
    println(f"symbol:     ${data.symbol}")
    println(f"bars:       ${data.length}")
    println(f"trades:     ${res.stats.tradeCount}")
    println(f"total ret:  ${res.stats.totalReturn * 100}%.2f%%")
    println(f"sharpe:     ${res.stats.sharpeRatio}%.4f")
    println(f"final eq:   ${res.equityCurve.last}%.2f")
