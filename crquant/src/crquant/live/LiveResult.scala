package crquant.live

import crquant.backtest.{PerformanceStats, Trade}

final case class LiveResult(
    equityCurve: Vector[Double],
    trades: Vector[Trade],
    stats: PerformanceStats,
    halted: Boolean,
    haltReason: Option[String],
    tickCount: Int
)
