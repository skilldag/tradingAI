package crquant.selection

import crquant.backtest.{PerformanceStats, Trade}
import java.time.Instant

final case class PortfolioBacktestResult(
    equityCurve: Vector[Double],
    rebalanceLog: Vector[(Instant, Vector[String])],
    trades: Vector[Trade],
    stats: PerformanceStats
)
