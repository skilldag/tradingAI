package crquant.sdk

import crquant.data.{AShareCostConfig, Bar, TimeSeries}
import crquant.data.provider.FieldStore
import crquant.selection.{
  PortfolioBacktestResult,
  PortfolioBroker,
  RebalanceSchedule,
}
import java.time.Instant

/** 组合回测事件循环 — CrQ 与 SDK 共用 */
object PortfolioBacktestLoop:

  def run(
      lifecycle: StrategyLifecycle,
      ctx: PortfolioStrategyContext,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      topK: Int,
      cost: AShareCostConfig,
      fieldStore: Option[FieldStore] = None,
      minuteFeeds: Map[String, TimeSeries] = Map.empty,
  ): PortfolioBacktestResult =
    val days    = tradingDays(feeds)
    val rebDays = RebalanceSchedule.rebalanceDays(ctx.params.rebalance, days)
    val broker  = PortfolioBroker(ctx.config.initialCash, cost)
    val barData = new PortfolioBarData(feeds, minuteFeeds, None)
    val equity  = Vector.newBuilder[Double]
    val eqTimes = Vector.newBuilder[Instant]
    val log     = Vector.newBuilder[(Instant, Vector[String])]

    ctx.bindRuntime(
      days = days,
      rebalanceDays = rebDays,
      rank = (factorId, lb) => PortfolioSdkRank.rankOnDay(factorId, lb, feeds, universeOn, ctx, topK),
      rankExpr = (exprId, lb) => PortfolioSdkRank.rankExprOnDay(exprId, lb, feeds, universeOn, ctx, topK, fieldStore),
      universe = feeds.keySet,
      broker = broker,
    )
    ctx.initTradeGateway(ord => lifecycle.handleOrder(ctx, ord))
    lifecycle.prepare(ctx)
    lifecycle.initialize(ctx)

    days.foreach { day =>
      val openBars  = openBarsOn(feeds, day)
      val closeBars = closeBarsOn(feeds, day)

      if openBars.nonEmpty && ctx.tradeGateway.hasPending then
        ctx.tradeGateway.executePendingAtOpen(
          openBars,
          topK,
          tr => lifecycle.handleTrade(ctx, tr),
        )
        log += day -> Vector("pending_orders")

      ctx.setDay(day)
      barData.setDay(day)
      ctx.updateClosePrices(closeBars.map { case (s, b) => s -> b.close })

      ctx.runScheduled(barData)
      lifecycle.beforeTrading(ctx, barData)

      if minuteFeeds.nonEmpty then
        val onTrade = (tr: SdkTrade) => lifecycle.handleTrade(ctx, tr)
        MinuteTickReplay.ticksOnDay(day, minuteFeeds).foreach { tick =>
          barData.setTickTime(tick.time)
          ctx.setTickInstant(tick.time)
          ctx.updateMarkPrice(tick.symbol, tick.price)
          lifecycle.handleTick(ctx, tick)
          ctx.tradeGateway.executePendingAtTick(tick, onTrade)
        }
        barData.clearTickTime()
        ctx.clearTickInstant()

      lifecycle.handleBar(ctx, barData)
      lifecycle.afterTrading(ctx, barData)

      val closePrices = closeBars.map { case (s, b) => s -> b.close }
      if closePrices.nonEmpty then
        equity += broker.equityAtClose(closePrices)
        eqTimes += day
    }

    val curve = equity.result()
    PortfolioBacktestResult(
      equityCurve = curve,
      equityTimes = eqTimes.result(),
      rebalanceLog = log.result(),
      trades = broker.trades,
      stats = crquant.backtest.Analyzer.fromEquity(curve, broker.trades.map(t =>
        crquant.backtest.Trade(t.time, t.side, t.size, t.price, t.commission)
      )),
    )

  def tradingDays(feeds: Map[String, TimeSeries]): Vector[Instant] =
    feeds.values.flatMap(_.bars.map(_.time)).toSet.toVector.sortBy(_.toEpochMilli)

  private def openBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    feeds.flatMap { case (sym, ts) => barOn(ts, day).map(sym -> _) }

  private def closeBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    openBarsOn(feeds, day)

  private def barOn(ts: TimeSeries, day: Instant): Option[Bar] =
    ts.bars.find(_.time == day)
