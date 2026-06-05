package crquant.selection

import crquant.backtest.PerformanceStats
import java.time.Instant

final case class PortfolioBacktestResult(
    equityCurve: Vector[Double],
    equityTimes: Vector[Instant],
    rebalanceLog: Vector[(Instant, Vector[String])],
    trades: Vector[PortfolioTrade],
    stats: PerformanceStats
)
