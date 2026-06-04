package crquant.backtest

import java.time.Instant

enum Side:
  case Buy, Sell

final case class Trade(
    time: Instant,
    side: Side,
    size: Int,
    price: Double,
    commission: Double
)
