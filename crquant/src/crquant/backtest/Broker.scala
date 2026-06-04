package crquant.backtest

import crquant.data.{Bar, Tick}
import java.time.Instant

enum PendingSide:
  case Buy, Sell

final case class PendingOrder(side: PendingSide, size: Int)

/** 多头经纪商：订单在下一根 K 线开盘价成交 */
final class Broker(initialCash: Double, val commissionRate: Double) extends ExecutionBroker:

  private var _cash      = initialCash
  private var _position  = 0
  private var _pending: Option[PendingOrder] = None
  private val _trades    = Vector.newBuilder[Trade]

  def cash: Double     = _cash
  def position: Int    = _position
  def trades: Vector[Trade] = _trades.result()

  def buy(size: Int): Unit =
    if size > 0 then _pending = Some(PendingOrder(PendingSide.Buy, size))

  def sell(size: Int): Unit =
    if size > 0 then _pending = Some(PendingOrder(PendingSide.Sell, size))

  /** 在 bar 开盘执行上一根 K 线提交的挂单 */
  def fillAtOpen(bar: Bar): Unit =
    fillAtPrice(bar.time, bar.open)

  /** 模拟实盘：在 tick 价格即时成交挂单 */
  def fillAtTick(tick: Tick): Unit =
    fillAtPrice(tick.time, tick.price)

  def equityAtClose(bar: Bar): Double =
    _cash + _position * bar.close

  def equityAtTick(tick: Tick): Double =
    _cash + _position * tick.price

  private def fillAtPrice(time: Instant, price: Double): Unit =
    _pending.foreach { order =>
      order.side match
        case PendingSide.Buy  => fillBuy(time, price, order.size)
        case PendingSide.Sell => fillSell(time, price, order.size)
      _pending = None
    }

  private def fillBuy(time: Instant, price: Double, size: Int): Unit =
    val cost = price * size
    val comm = cost * commissionRate
    val total = cost + comm
    if total <= _cash + 1e-9 then
      _cash -= total
      _position += size
      _trades += Trade(time, Side.Buy, size, price, comm)

  private def fillSell(time: Instant, price: Double, size: Int): Unit =
    val qty = math.min(size, _position)
    if qty > 0 then
      val proceeds = price * qty
      val comm     = proceeds * commissionRate
      _cash += proceeds - comm
      _position -= qty
      _trades += Trade(time, Side.Sell, qty, price, comm)
