package crquant.sdk

import crquant.data.Bar
import crquant.selection.{PortfolioBroker, PortfolioTrade}
import java.time.Instant
import scala.collection.mutable

/** 待执行委托队列 + 查询 — R2/R3 下单 API 实现 */
final class PortfolioTradeGateway(
    private val ctx: PortfolioStrategyContext,
    private val onOrder: SdkOrder => Unit,
):

  private val pending     = mutable.ArrayBuffer[PendingOrder]()
  private val orderBook   = mutable.ArrayBuffer[SdkOrder]()
  private val tradeBook   = mutable.ArrayBuffer[SdkTrade]()
  private var nextOrderId = 1L

  // ==================== TradeApi ====================

  def rebalanceEqualWeight(symbols: Seq[Symbol]): Unit =
    pending += PendingOrder.RebalanceEqualWeight(symbols.toVector)

  def rebalanceToWeights(weights: Map[Symbol, Double]): Unit =
    pending += PendingOrder.RebalanceToWeights(weights)

  def order(symbol: Symbol, qty: Int, limitPrice: Option[Double]): OrderId =
    val id = allocOrder(symbol, if qty >= 0 then OrderSide.Buy else OrderSide.Sell, math.abs(qty))
    pending += PendingOrder.MarketQty(symbol, qty, id, limitPrice)
    id

  def orderTarget(symbol: Symbol, targetQty: Int): OrderId =
    val id = allocOrder(symbol, OrderSide.Buy, targetQty)
    pending += PendingOrder.TargetQty(symbol, targetQty, id)
    id

  def orderTargetPercent(symbol: Symbol, pct: Double): OrderId =
    val id = allocOrder(symbol, OrderSide.Buy, 0)
    pending += PendingOrder.TargetPercent(symbol, pct, id)
    id

  def orderTargetValue(symbol: Symbol, value: Double): OrderId =
    val id = allocOrder(symbol, OrderSide.Buy, 0)
    pending += PendingOrder.TargetValue(symbol, value, id)
    id

  def orderValue(symbol: Symbol, value: Double): OrderId =
    val side = if value >= 0 then OrderSide.Buy else OrderSide.Sell
    val id   = allocOrder(symbol, side, 0)
    pending += PendingOrder.OrderValue(symbol, value, id)
    id

  def orderPercent(symbol: Symbol, pct: Double): OrderId =
    val side = if pct >= 0 then OrderSide.Buy else OrderSide.Sell
    val id   = allocOrder(symbol, side, 0)
    pending += PendingOrder.OrderPercent(symbol, pct, id)
    id

  def orderLots(symbol: Symbol, lots: Int): OrderId =
    order(symbol, lots * 100, None)

  def cancelOrder(orderId: OrderId): Boolean =
    val idx = pending.indexWhere(p => PendingOrder.orderIdOf(p).contains(orderId))
    if idx < 0 then false
    else
      pending.remove(idx)
      markCancelled(orderId)
      true

  // ==================== OrderQueryApi ====================

  def openOrders: Seq[SdkOrder] = orderBook.filter(_.status == OrderStatus.Pending).toSeq
  def orders: Seq[SdkOrder]     = orderBook.toSeq
  def trades: Seq[SdkTrade]     = tradeBook.toSeq
  def order(id: OrderId): Option[SdkOrder] = orderBook.find(_.id == id)

  // ==================== 开盘执行 ====================

  def executePendingAtOpen(openBars: Map[String, Bar], topK: Int, onTrade: SdkTrade => Unit): Unit =
    cancelNonTradable(openBars)
    val broker = ctx.brokerOrThrow
    val batch  = pending.toVector
    pending.clear()
    val requeue = mutable.ArrayBuffer[PendingOrder]()
    batch.foreach {
      case PendingOrder.RebalanceEqualWeight(symbols) =>
        broker.executeRebalance(symbols, priceBars(openBars), topK)
        recordBrokerFills(broker, onTrade)

      case PendingOrder.RebalanceToWeights(weights) =>
        broker.executeRebalanceToWeights(weights, priceBars(openBars))
        recordBrokerFills(broker, onTrade)

      case PendingOrder.MarketQty(sym, qty, oid, limit) =>
        openBars.get(sym).foreach { bar =>
          val lot   = ctx.config.effectiveCost.lotSize
          val (fill, remain) = TradeExecution.volumeCapQty(qty, bar, ctx.config.volumeLimit, lot)
          if fill != 0 then
            exec(sym, oid, limit, Map(sym -> bar), onTrade) { b =>
              broker.executeMarketQty(sym, fill, execBar(b, oid))
            }
          if remain != 0 then requeue += PendingOrder.MarketQty(sym, remain, oid, limit)
        }

      case PendingOrder.TargetQty(sym, targetQty, oid, limit) =>
        exec(sym, oid, limit, openBars, onTrade) { bar =>
          broker.executeTargetQty(sym, targetQty, execBar(bar, oid))
        }

      case PendingOrder.TargetPercent(sym, pct, oid, limit) =>
        exec(sym, oid, limit, openBars, onTrade) { bar =>
          val px     = execPrice(bar, oid)
          val equity = broker.equityAtClose(openBars.map { case (s, b) => s -> execPriceForSide(b, OrderSide.Buy) })
          broker.executeTargetPercent(sym, pct, execBar(bar, oid), equity)
        }

      case PendingOrder.TargetValue(sym, value, oid, limit) =>
        exec(sym, oid, limit, openBars, onTrade) { bar =>
          broker.executeTargetValue(sym, value, execBar(bar, oid))
        }

      case PendingOrder.OrderValue(sym, value, oid, limit) =>
        openBars.get(sym).foreach { bar =>
          val lot = ctx.config.effectiveCost.lotSize
          val estQty =
            if value == 0 then 0
            else
              val px = execPrice(bar, oid)
              if px <= 0 then 0 else (value / px).toInt
          val (fillVal, remainVal): (Double, Double) =
            if estQty == 0 then (value, 0.0)
            else
              val (qFill, qRem) = TradeExecution.volumeCapQty(estQty, bar, ctx.config.volumeLimit, lot)
              val fillV = if qFill == 0 then 0.0 else value * qFill.toDouble / estQty.toDouble
              val remV  = value - fillV
              (fillV, if math.abs(remV) < 1e-9 then 0.0 else remV)
          if math.abs(fillVal) > 1e-9 then
            exec(sym, oid, limit, Map(sym -> bar), onTrade) { b =>
              broker.executeOrderValue(sym, fillVal, execBar(b, oid))
            }
          if math.abs(remainVal) > 1e-9 then requeue += PendingOrder.OrderValue(sym, remainVal, oid, limit)
        }

      case PendingOrder.OrderPercent(sym, pct, oid, limit) =>
        exec(sym, oid, limit, openBars, onTrade) { bar =>
          val equity = broker.equityAtClose(openBars.map { case (s, b) => s -> execPriceForSide(b, OrderSide.Buy) })
          broker.executeOrderPercent(sym, pct, execBar(bar, oid), equity)
        }
    }
    pending ++= requeue

  def hasPending: Boolean = pending.nonEmpty

  /** tick 即时撮合 — 仅 MarketQty / OrderValue，需 config.tickImmediate */
  def executePendingAtTick(tick: SdkTick, onTrade: SdkTrade => Unit): Unit =
    if !ctx.config.tickImmediate then return
    val broker = ctx.brokerOrThrow
    val bar    = Bar(tick.time, tick.price, tick.price, tick.price, tick.price, tick.size)
    var i      = 0
    while i < pending.length do
      pending(i) match
        case PendingOrder.MarketQty(sym, qty, oid, limit) if sym == tick.symbol =>
          execBar(sym, oid, limit, bar, onTrade)(b => broker.executeMarketQty(sym, qty, b))
          pending.remove(i)
        case PendingOrder.OrderValue(sym, value, oid, limit) if sym == tick.symbol =>
          execBar(sym, oid, limit, bar, onTrade)(b => broker.executeOrderValue(sym, value, b))
          pending.remove(i)
        case _ =>
          i += 1

  private def cancelNonTradable(bars: Map[String, Bar]): Unit =
    if !ctx.config.autoCancelNonTradable then return
    var i = 0
    while i < pending.length do
      PendingOrder.symbolOf(pending(i)) match
        case None => i += 1
        case Some(sym) =>
          if bars.get(sym).exists(TradeExecution.isTradable) then i += 1
          else
            PendingOrder.orderIdOf(pending(i)).foreach(markCancelled)
            pending.remove(i)

  private def priceBars(bars: Map[String, Bar]): Map[String, Bar] =
    bars.map { case (sym, bar) => sym -> execBarAt(bar, execPriceForSide(bar, OrderSide.Buy)) }

  private def execPrice(bar: Bar, oid: OrderId): Double =
    val side = orderBook.find(_.id == oid).map(_.side).getOrElse(OrderSide.Buy)
    execPriceForSide(bar, side)

  private def execPriceForSide(bar: Bar, side: OrderSide): Double =
    TradeExecution.execPrice(bar, side, ctx.config.orderPriceFieldBuy, ctx.config.orderPriceFieldSell)

  private def execBar(bar: Bar, oid: OrderId): Bar =
    execBarAt(bar, execPrice(bar, oid))

  private def execBarAt(bar: Bar, px: Double): Bar =
    bar.copy(open = px, close = px, high = math.max(bar.high, px), low = math.min(bar.low, px))

  private def exec(
      sym: Symbol,
      oid: OrderId,
      limit: Option[Double],
      openBars: Map[String, Bar],
      onTrade: SdkTrade => Unit,
  )(run: Bar => Vector[PortfolioTrade]): Unit =
    openBars.get(sym).foreach(execBar(sym, oid, limit, _, onTrade)(run))

  private def execBar(
      sym: Symbol,
      oid: OrderId,
      limit: Option[Double],
      bar: Bar,
      onTrade: SdkTrade => Unit,
  )(run: Bar => Vector[PortfolioTrade]): Unit =
    val side = orderBook.find(_.id == oid).map(_.side).getOrElse(OrderSide.Buy)
    val px   = execPrice(bar, oid)
    if limitAllowed(side, px, limit) then
      val fills = run(bar)
      markFilled(oid, bar.time, fills)
      emitSdkTrades(oid, fills, onTrade)
    else markRejected(oid, bar.time, "limit not met")

  // ==================== 工具 ====================

  private def limitAllowed(side: OrderSide, open: Double, limit: Option[Double]): Boolean =
    limit match
      case None    => true
      case Some(lp) =>
        side match
          case OrderSide.Buy  => open <= lp + 1e-9
          case OrderSide.Sell => open >= lp - 1e-9

  private def allocOrder(symbol: Symbol, side: OrderSide, qty: Int): OrderId =
    val id = nextOrderId
    nextOrderId += 1
    val now = ctx.currentInstant.getOrElse(Instant.EPOCH)
    val ord = SdkOrder(id, symbol, side, qty, OrderStatus.Pending, now)
    orderBook += ord
    onOrder(ord)
    id

  private def markFilled(oid: OrderId, time: Instant, fills: Vector[PortfolioTrade]): Unit =
    updateOrder(oid) { old =>
      if fills.isEmpty then old.copy(status = OrderStatus.Rejected, message = Some("no fill"))
      else
        val f = fills.head
        old.copy(
          status = OrderStatus.Filled,
          filledAt = Some(time),
          filledQty = fills.map(_.size).sum,
          filledPrice = Some(f.price),
        )
    }

  private def markRejected(oid: OrderId, time: Instant, msg: String): Unit =
    updateOrder(oid)(_.copy(status = OrderStatus.Rejected, filledAt = Some(time), message = Some(msg)))

  private def markCancelled(oid: OrderId): Unit =
    updateOrder(oid)(_.copy(status = OrderStatus.Cancelled))

  private def updateOrder(oid: OrderId)(fn: SdkOrder => SdkOrder): Unit =
    val idx = orderBook.indexWhere(_.id == oid)
    if idx >= 0 then
      orderBook(idx) = fn(orderBook(idx))
      onOrder(orderBook(idx))

  private def recordBrokerFills(broker: PortfolioBroker, onTrade: SdkTrade => Unit): Unit =
    broker.drainRecentTrades().foreach { pt =>
      val oid  = nextOrderId
      nextOrderId += 1
      val side = if pt.side == crquant.backtest.Side.Buy then OrderSide.Buy else OrderSide.Sell
      val tr   = SdkTrade(oid, pt.symbol, side, pt.size, pt.price, pt.commission, pt.time)
      tradeBook += tr
      onTrade(tr)
    }

  private def emitSdkTrades(oid: OrderId, fills: Vector[PortfolioTrade], onTrade: SdkTrade => Unit): Unit =
    fills.foreach { pt =>
      val side = if pt.side == crquant.backtest.Side.Buy then OrderSide.Buy else OrderSide.Sell
      val tr   = SdkTrade(oid, pt.symbol, side, pt.size, pt.price, pt.commission, pt.time)
      tradeBook += tr
      onTrade(tr)
    }
