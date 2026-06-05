package crquant.selection

import crquant.backtest.Side
import crquant.data.{AShareCostConfig, Bar}
import java.time.Instant

/** 多标的组合经纪：A 股 T+1、整手、卖出印花税 */
final class PortfolioBroker(initialCash: Double, val cost: AShareCostConfig):

  private var cash        = initialCash
  private var pos         = Map.empty[String, Int]
  private var boughtToday = Map.empty[String, Int]
  private var lastDay     = -1L
  private val tradeLog    = Vector.newBuilder[PortfolioTrade]

  def positions: Map[String, Int] = pos
  def trades: Vector[PortfolioTrade] = tradeLog.result()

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

  private def rollSession(time: Instant): Unit =
    val day = time.getEpochSecond / 86400L
    if day != lastDay then
      lastDay = day
      boughtToday = Map.empty

  private def lotShares(raw: Double): Int =
    val lot = cost.lotSize.max(1)
    (raw.toInt / lot) * lot

  private def fillBuy(sym: String, time: Instant, price: Double, size: Int): Unit =
    val qty = lotShares(size.toDouble)
    if qty <= 0 then return
    val slip  = 1.0 + cost.slippageBps / 10_000.0
    val px    = price * slip
    val total = px * qty + px * qty * cost.commissionRate
    if total <= cash + 1e-9 then
      cash -= total
      pos = pos.updated(sym, pos.getOrElse(sym, 0) + qty)
      boughtToday = boughtToday.updated(sym, boughtToday.getOrElse(sym, 0) + qty)
      tradeLog += PortfolioTrade(sym, time, Side.Buy, qty, px, px * qty * cost.commissionRate)

  private def fillSell(sym: String, time: Instant, price: Double, size: Int): Unit =
    val held     = pos.getOrElse(sym, 0)
    val sellable = held - boughtToday.getOrElse(sym, 0)
    val qty      = math.min(lotShares(size.toDouble), sellable)
    if qty <= 0 then return
    val slip     = 1.0 - cost.slippageBps / 10_000.0
    val px       = price * slip
    val proceeds = px * qty
    val comm     = proceeds * cost.commissionRate + proceeds * cost.stampTaxRate
    cash += proceeds - comm
    val left = held - qty
    pos = if left <= 0 then pos - sym else pos.updated(sym, left)
    tradeLog += PortfolioTrade(sym, time, Side.Sell, qty, px, comm)
