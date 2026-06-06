package crquant.selection

import crquant.backtest.Side
import crquant.data.{AShareCostConfig, Bar}
import java.time.Instant

/** 多标的组合经纪：A 股 T+1、整手、卖出印花税 */
final class PortfolioBroker(initialCash: Double, val cost: AShareCostConfig):

  private var cash        = initialCash
  private var pos         = Map.empty[String, Int]
  private var avgCostMap  = Map.empty[String, Double]
  private var boughtToday = Map.empty[String, Int]
  private var lastDay     = -1L
  private val tradeLog    = Vector.newBuilder[PortfolioTrade]
  private var tradeCursor = 0

  def positions: Map[String, Int] = pos
  def cashBalance: Double = cash
  def trades: Vector[PortfolioTrade] = tradeLog.result()

  def avgCost(symbol: String): Double = avgCostMap.getOrElse(symbol, 0.0)

  /** 自上次 drain 以来新增的成交 */
  def drainRecentTrades(): Vector[PortfolioTrade] =
    val all = tradeLog.result()
    val slice = all.slice(tradeCursor, all.size)
    tradeCursor = all.size
    slice

  def equityAtClose(prices: Map[String, Double]): Double =
    cash + pos.iterator.map { case (s, q) => q * prices.getOrElse(s, 0.0) }.sum

  def executeRebalance(target: Vector[String], openBars: Map[String, Bar], topK: Int): Unit =
    openBars.values.headOption.foreach(b => rollSession(b.time))
    val prices = openBars.map { case (s, b) => s -> b.open }
    val equity = equityAtClose(prices)
    val per    = if topK <= 0 then 0.0 else equity / topK.toDouble

    pos.keys.toVector.filterNot(target.contains).foreach { sym =>
      openBars.get(sym).foreach { bar =>
        val qty = pos.getOrElse(sym, 0)
        if qty > 0 then fillSell(sym, bar.time, bar.open, qty)
      }
    }

    target.foreach { sym =>
      openBars.get(sym).foreach { bar =>
        val cur    = pos.getOrElse(sym, 0)
        val curVal = cur * bar.open
        val need   = per - curVal
        if need > bar.open * cost.lotSize.max(1) - 1e-9 then
          val add = lotShares(need / bar.open)
          if add > 0 then fillBuy(sym, bar.time, bar.open, add)
      }
    }

  /** 按权重表调仓 — 权重和可 ≠1，按 totalValue 缩放；先卖后买 */
  def executeRebalanceToWeights(weights: Map[String, Double], openBars: Map[String, Bar]): Unit =
    openBars.values.headOption.foreach(b => rollSession(b.time))
    val prices = openBars.map { case (s, b) => s -> b.open }
    val equity = equityAtClose(prices)
    val sum    = weights.values.sum
    val w      = if sum > 1e-9 then weights.map { case (s, v) => s -> v / sum } else weights

    pos.keys.toVector.filterNot(w.contains).foreach { sym =>
      openBars.get(sym).foreach { bar =>
        val qty = pos.getOrElse(sym, 0)
        if qty > 0 then fillSell(sym, bar.time, bar.open, qty)
      }
    }

    w.foreach { case (sym, wt) =>
      openBars.get(sym).foreach { bar =>
        val targetVal = equity * wt
        val curQty    = pos.getOrElse(sym, 0)
        val curVal    = curQty * bar.open
        val excess    = curVal - targetVal
        if excess > bar.open * cost.lotSize.max(1) - 1e-9 then
          fillSell(sym, bar.time, bar.open, lotShares(excess / bar.open))
      }
    }

    w.foreach { case (sym, wt) =>
      openBars.get(sym).foreach { bar =>
        val targetVal = equity * wt
        val curQty    = pos.getOrElse(sym, 0)
        val curVal    = curQty * bar.open
        val need      = targetVal - curVal
        if need > bar.open * cost.lotSize.max(1) - 1e-9 then
          fillBuy(sym, bar.time, bar.open, lotShares(need / bar.open))
      }
    }

  def executeMarketQty(symbol: String, qty: Int, bar: Bar): Vector[PortfolioTrade] =
    rollSession(bar.time)
    if qty > 0 then fillBuy(symbol, bar.time, bar.open, qty).toVector
    else if qty < 0 then fillSell(symbol, bar.time, bar.open, -qty).toVector
    else Vector.empty

  def executeTargetQty(symbol: String, targetQty: Int, bar: Bar): Vector[PortfolioTrade] =
    rollSession(bar.time)
    val cur = pos.getOrElse(symbol, 0)
    val delta = targetQty - cur
    if delta > 0 then fillBuy(symbol, bar.time, bar.open, delta).toVector
    else if delta < 0 then fillSell(symbol, bar.time, bar.open, -delta).toVector
    else Vector.empty

  def executeTargetPercent(symbol: String, pct: Double, bar: Bar, portfolioEquity: Double): Vector[PortfolioTrade] =
    rollSession(bar.time)
    val targetVal = portfolioEquity * pct
    val curQty    = pos.getOrElse(symbol, 0)
    val curVal    = curQty * bar.open
    val deltaVal  = targetVal - curVal
    if math.abs(deltaVal) < bar.open * cost.lotSize.max(1) - 1e-9 then Vector.empty
    else if deltaVal > 0 then fillBuy(symbol, bar.time, bar.open, lotShares(deltaVal / bar.open)).toVector
    else fillSell(symbol, bar.time, bar.open, lotShares(-deltaVal / bar.open)).toVector

  def executeTargetValue(symbol: String, targetValue: Double, bar: Bar): Vector[PortfolioTrade] =
    rollSession(bar.time)
    val curQty = pos.getOrElse(symbol, 0)
    val curVal = curQty * bar.open
    val delta  = targetValue - curVal
    if math.abs(delta) < bar.open * cost.lotSize.max(1) - 1e-9 then Vector.empty
    else if delta > 0 then fillBuy(symbol, bar.time, bar.open, lotShares(delta / bar.open)).toVector
    else fillSell(symbol, bar.time, bar.open, lotShares(-delta / bar.open)).toVector

  /** 按金额买卖（+买 −卖），相对当前增量 */
  def executeOrderValue(symbol: String, value: Double, bar: Bar): Vector[PortfolioTrade] =
    rollSession(bar.time)
    if math.abs(value) < bar.open * cost.lotSize.max(1) - 1e-9 then Vector.empty
    else if value > 0 then fillBuy(symbol, bar.time, bar.open, lotShares(value / bar.open)).toVector
    else fillSell(symbol, bar.time, bar.open, lotShares(-value / bar.open)).toVector

  /** 按组合权益比例买卖（+买 −卖），非目标仓位 */
  def executeOrderPercent(symbol: String, pct: Double, bar: Bar, portfolioEquity: Double): Vector[PortfolioTrade] =
    executeOrderValue(symbol, portfolioEquity * pct, bar)

  private def rollSession(time: Instant): Unit =
    val day = time.getEpochSecond / 86400L
    if day != lastDay then
      lastDay = day
      boughtToday = Map.empty

  private def lotShares(raw: Double): Int =
    val lot = cost.lotSize.max(1)
    (raw.toInt / lot) * lot

  private def fillBuy(sym: String, time: Instant, price: Double, size: Int): Option[PortfolioTrade] =
    val qty = lotShares(size.toDouble)
    if qty <= 0 then None
    else
      val slip  = 1.0 + cost.slippageBps / 10_000.0
      val px    = price * slip
      val comm  = math.max(px * qty * cost.commissionRate, if cost.minCommission > 0 then cost.minCommission else 0.0)
      val total = px * qty + comm
      if total <= cash + 1e-9 then
        cash -= total
        val oldQty = pos.getOrElse(sym, 0)
        val oldAvg = avgCostMap.getOrElse(sym, 0.0)
        val newQty = oldQty + qty
        val newAvg = if newQty <= 0 then px else (oldAvg * oldQty + px * qty) / newQty
        pos = pos.updated(sym, newQty)
        avgCostMap = avgCostMap.updated(sym, newAvg)
        boughtToday = boughtToday.updated(sym, boughtToday.getOrElse(sym, 0) + qty)
        val t = PortfolioTrade(sym, time, Side.Buy, qty, px, comm)
        tradeLog += t
        Some(t)
      else None

  private def fillSell(sym: String, time: Instant, price: Double, size: Int): Option[PortfolioTrade] =
    val held     = pos.getOrElse(sym, 0)
    val sellable = held - boughtToday.getOrElse(sym, 0)
    val qty      = math.min(lotShares(size.toDouble), sellable)
    if qty <= 0 then None
    else
      val slip     = 1.0 - cost.slippageBps / 10_000.0
      val px       = price * slip
      val proceeds = px * qty
      val comm     = math.max(
        proceeds * cost.effectiveSellCommissionRate + proceeds * cost.stampTaxRate,
        if cost.minCommission > 0 then cost.minCommission else 0.0,
      )
      cash += proceeds - comm
      val left = held - qty
      pos = if left <= 0 then pos - sym else pos.updated(sym, left)
      if left <= 0 then avgCostMap = avgCostMap - sym
      val t = PortfolioTrade(sym, time, Side.Sell, qty, px, comm)
      tradeLog += t
      Some(t)
