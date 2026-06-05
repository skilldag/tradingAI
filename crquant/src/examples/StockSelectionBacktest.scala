package examples

import crquant.data.{AShareCostConfig, DataHub}
import crquant.selection.{PoolSource, PortfolioBacktest, PortfolioUniverse}
import java.nio.file.Path

/** 组合动量选股月度调仓回测；可选指数池（PIT 成分过滤） */
object StockSelectionBacktest:

  def main(args: Array[String]): Unit =
    val topK   = args.headOption.flatMap(_.toIntOption).getOrElse(5)
    val pool   = args.lift(1).getOrElse("watchlist")
    val wlPath = Path.of("data/universe/watchlist.txt")
    val source = PoolSource.fromString(pool, wlPath)
    val root   = DataHub.defaultDataRoot
    val loaded = PortfolioUniverse.load(source, root)
    require(loaded.feeds.size >= 2, s"need >= 2 symbols with qlib data, got ${loaded.feeds.size}")

    val cost = AShareCostConfig.loadFromMeta(root)
    val res  = PortfolioBacktest.run(
      loaded.feeds,
      topK = topK,
      cost = cost,
      universeOn = loaded.universeOn
    )

    println("=== crquant: StockSelectionBacktest ===")
    println(f"pool:     ${loaded.label}")
    println(f"symbols:  ${loaded.feeds.size}")
    println(f"rebalances: ${res.rebalanceLog.size}")
    println(f"trades:   ${res.stats.tradeCount}")
    println(f"total ret: ${res.stats.totalReturn * 100}%.2f%%")
    println(f"sharpe:   ${res.stats.sharpeRatio}%.4f")
    println(f"max dd:   ${res.stats.maxDrawdown * 100}%.2f%%")
