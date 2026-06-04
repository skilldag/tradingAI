package examples

import crquant.data.{AShareCostConfig, AdjustKind, DataCatalog}
import crquant.selection.{PortfolioBacktest, Universe}
import java.nio.file.Path

/** 组合动量选股月度调仓回测 */
object StockSelectionBacktest:

  def main(args: Array[String]): Unit =
    val topK   = args.headOption.flatMap(_.toIntOption).getOrElse(5)
    val wlPath = Path.of("data/universe/watchlist.txt")
    val root   = DataCatalog.defaultDataRoot
    val uni    = Universe.load(wlPath, root)
    val feeds  = DataCatalog.load(root).loadMany(uni.symbols, AdjustKind.Qfq)
    require(feeds.size >= 2, s"need >= 2 symbols with qfq data, got ${feeds.size}")

    val cost = AShareCostConfig.loadFromMeta(root)
    val res  = PortfolioBacktest.run(feeds, topK = topK, cost = cost)

    println("=== crquant: StockSelectionBacktest ===")
    println(f"symbols:  ${feeds.size}")
    println(f"rebalances: ${res.rebalanceLog.size}")
    println(f"trades:   ${res.stats.tradeCount}")
    println(f"total ret: ${res.stats.totalReturn * 100}%.2f%%")
    println(f"sharpe:   ${res.stats.sharpeRatio}%.4f")
    println(f"max dd:   ${res.stats.maxDrawdown * 100}%.2f%%")
