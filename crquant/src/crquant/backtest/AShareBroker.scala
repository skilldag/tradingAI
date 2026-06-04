package crquant.backtest

import crquant.data.{AShareCostConfig, Bar, Tick}
import java.time.Instant

/** A 股规则：T+1、100 股整数、卖出印花税 */
final class AShareBroker(initialCash: Double, val cost: AShareCostConfig) extends ExecutionBroker:

  private var _cash      = initialCash
  private var _position  = 0
  private var _pending: Option[PendingOrder] = None
  private val _trades    = Vector.newBuilder[Trade]
  private var _boughtTodayQty = 0
  private var _lastEpochDay   = -1L

  def cash: Double              = _cash
  def position: Int             = _position
  def trades: Vector[Trade]     = _trades.result()

  def buy(size: Int): Unit =
    val qty = lotRound(size)
    if qty > 0 then _pending = Some(PendingOrder(PendingSide.Buy, qty))

  def sell(size: Int): Unit =
    val qty = lotRound(size)
    if qty > 0 then _pending = Some(PendingOrder(PendingSide.Sell, qty))

  def fillAtOpen(bar: Bar): Unit =
    rollSession(bar.time)
    fillAtPrice(bar.time, bar.open)

  def fillAtTick(tick: Tick): Unit =
    rollSession(tick.time)
    fillAtPrice(tick.time, tick.price)

  def equityAtClose(bar: Bar): Double = _cash + _position * bar.close
  def equityAtTick(tick: Tick): Double = _cash + _position * tick.price

  private def rollSession(time: Instant): Unit =
    val day = time.getEpochSecond / 86400L
    if day != _lastEpochDay then
      _lastEpochDay = day
      _boughtTodayQty = 0

  private def lotRound(size: Int): Int =
    val lot = cost.lotSize.max(1)
    (size / lot) * lot

  private def fillAtPrice(time: Instant, price: Double): Unit =
    _pending.foreach { order =>
      order.side match
        case PendingSide.Buy  => fillBuy(time, price, order.size)
        case PendingSide.Sell => fillSell(time, price, order.size)
      _pending = None
    }

  private def fillBuy(time: Instant, price: Double, size: Int): Unit =
    val slip = 1.0 + cost.slippageBps / 10_000.0
    val px   = price * slip
    val costAmt = px * size
    val comm    = costAmt * cost.commissionRate
    val total   = costAmt + comm
    if total <= _cash + 1e-9 then
      _cash -= total
      _position += size
      _boughtTodayQty += size
      _trades += Trade(time, Side.Buy, size, px, comm)

  private def fillSell(time: Instant, price: Double, size: Int): Unit =
    val sellable = _position - _boughtTodayQty
    val qty      = math.min(lotRound(size), sellable)
    if qty > 0 then
      val slip     = 1.0 - cost.slippageBps / 10_000.0
      val px       = price * slip
      val proceeds = px * qty
      val comm     = proceeds * cost.commissionRate + proceeds * cost.stampTaxRate
      _cash += proceeds - comm
      _position -= qty
      _trades += Trade(time, Side.Sell, qty, px, comm)
