package crquant.backtest

final case class BacktestResult(
    equityCurve: Vector[Double],
    trades: Vector[Trade],
    stats: PerformanceStats
)
