package crquant.selection

import crquant.backtest.Side
import java.time.Instant

final case class PortfolioTrade(
    symbol: String,
    time: Instant,
    side: Side,
    size: Int,
    price: Double,
    commission: Double
)
