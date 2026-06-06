package crquant.sdk

import java.time.Instant

type OrderId = Long

enum OrderStatus:
  case Pending, Filled, Cancelled, Rejected

enum OrderSide:
  case Buy, Sell

final case class SdkOrder(
    id: OrderId,
    symbol: Symbol,
    side: OrderSide,
    qty: Int,
    status: OrderStatus,
    createdAt: Instant,
    filledAt: Option[Instant] = None,
    filledQty: Int = 0,
    filledPrice: Option[Double] = None,
    message: Option[String] = None,
)

final case class SdkTrade(
    orderId: OrderId,
    symbol: Symbol,
    side: OrderSide,
    qty: Int,
    price: Double,
    commission: Double,
    time: Instant,
)

/** 待下一开盘执行的指令 */
enum PendingOrder:
  case RebalanceEqualWeight(symbols: Vector[Symbol])
  case MarketQty(symbol: Symbol, qty: Int, orderId: OrderId, limitPrice: Option[Double] = None)
  case TargetQty(symbol: Symbol, targetQty: Int, orderId: OrderId, limitPrice: Option[Double] = None)
  case TargetPercent(symbol: Symbol, pct: Double, orderId: OrderId, limitPrice: Option[Double] = None)
  case TargetValue(symbol: Symbol, value: Double, orderId: OrderId, limitPrice: Option[Double] = None)
  case OrderValue(symbol: Symbol, value: Double, orderId: OrderId, limitPrice: Option[Double] = None)
  case OrderPercent(symbol: Symbol, pct: Double, orderId: OrderId, limitPrice: Option[Double] = None)
  case RebalanceToWeights(weights: Map[Symbol, Double])

object PendingOrder:
  def orderIdOf(po: PendingOrder): Option[OrderId] = po match
    case PendingOrder.RebalanceEqualWeight(_) => None
    case PendingOrder.MarketQty(_, _, id, _)    => Some(id)
    case PendingOrder.TargetQty(_, _, id, _)    => Some(id)
    case PendingOrder.TargetPercent(_, _, id, _) => Some(id)
    case PendingOrder.TargetValue(_, _, id, _)  => Some(id)
    case PendingOrder.OrderValue(_, _, id, _)   => Some(id)
    case PendingOrder.OrderPercent(_, _, id, _) => Some(id)
    case PendingOrder.RebalanceToWeights(_)     => None

  def symbolOf(po: PendingOrder): Option[Symbol] = po match
    case PendingOrder.RebalanceEqualWeight(_)     => None
    case PendingOrder.RebalanceToWeights(_)       => None
    case PendingOrder.MarketQty(sym, _, _, _)     => Some(sym)
    case PendingOrder.TargetQty(sym, _, _, _)     => Some(sym)
    case PendingOrder.TargetPercent(sym, _, _, _) => Some(sym)
    case PendingOrder.TargetValue(sym, _, _, _)   => Some(sym)
    case PendingOrder.OrderValue(sym, _, _, _)    => Some(sym)
    case PendingOrder.OrderPercent(sym, _, _, _)  => Some(sym)
