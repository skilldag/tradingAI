package crquant.sdk

import crquant.backtest.PerformanceStats
import crquant.data.provider.FieldStore
import crquant.selection.{PortfolioBroker, PortfolioTrade, RebalanceSchedule}
import crquant.live.RiskMonitor
import crquant.data.{AShareCostConfig, Bar, TimeSeries}
import java.time.{Instant, ZoneOffset}

final case class PortfolioLiveResult(
    equityCurve: Vector[Double],
    equityTimes: Vector[Instant],
    trades: Vector[PortfolioTrade],
    stats: PerformanceStats,
    halted: Boolean,
    haltReason: Option[String],
    tickCount: Int,
)

/** SDK 纸面 Live — 历史 tick 回放 + 风控 */
object PortfolioLiveLoop:

  def run(
      lifecycle: StrategyLifecycle,
      ctx: PortfolioStrategyContext,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      topK: Int,
      cost: AShareCostConfig,
      minuteFeeds: Map[String, TimeSeries] = Map.empty,
      fieldStore: Option[FieldStore] = None,
      risk: RiskMonitor = RiskMonitor(100_000.0),
      ticksPerBar: Int = 4,
  ): PortfolioLiveResult =
    val days     = PortfolioBacktestLoop.tradingDays(feeds)
    val rebDays  = RebalanceSchedule.rebalanceDays(ctx.params.rebalance, days)
    val broker   = PortfolioBroker(ctx.config.initialCash, cost)
    val barData  = new PortfolioBarData(feeds, minuteFeeds, None)
    val allTicks = SimulatedPortfolioFeed.ticks(feeds, minuteFeeds, ticksPerBar)
    val equity   = Vector.newBuilder[Double]
    val eqTimes  = Vector.newBuilder[Instant]
    var tickCount = 0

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
    val onTrade = (tr: SdkTrade) => lifecycle.handleTrade(ctx, tr)

    risk.check(ctx.config.initialCash, days.headOption.getOrElse(Instant.EPOCH))

    var dayIdx = 0
    while dayIdx < days.length && !risk.halted do
      val day       = days(dayIdx)
      val openBars  = barsOnDay(feeds, day)
      val closeBars = openBars

      if openBars.nonEmpty && ctx.tradeGateway.hasPending then
        ctx.tradeGateway.executePendingAtOpen(openBars, topK, onTrade)

      ctx.setDay(day)
      barData.setDay(day)
      ctx.updateClosePrices(closeBars.map { case (s, b) => s -> b.close })
      ctx.runScheduled(barData)
      var markPrices = closeBars.map { case (s, b) => s -> b.close }

      lifecycle.beforeTrading(ctx, barData)

      val dayKey = tradingDayOf(day)
      allTicks.filter(t => tradingDayOf(t.time) == dayKey).foreach { tick =>
        if !risk.halted then
          tickCount += 1
          barData.setTickTime(tick.time)
          ctx.setTickInstant(tick.time)
          ctx.updateMarkPrice(tick.symbol, tick.price)
          markPrices = markPrices.updated(tick.symbol, tick.price)
          lifecycle.handleTick(ctx, tick)
          ctx.tradeGateway.executePendingAtTick(tick, onTrade)
          risk.check(broker.equityAtClose(markPrices), tick.time)
      }
      barData.clearTickTime()
      ctx.clearTickInstant()

      if !risk.halted then
        lifecycle.handleBar(ctx, barData)
        lifecycle.afterTrading(ctx, barData)
        if closeBars.nonEmpty then
          equity += broker.equityAtClose(closeBars.map { case (s, b) => s -> b.close })
          eqTimes += day
      dayIdx += 1

    finalize(equity.result(), eqTimes.result(), broker, risk, tickCount)

  private def finalize(
      curve: Vector[Double],
      times: Vector[Instant],
      broker: PortfolioBroker,
      risk: RiskMonitor,
      tickCount: Int,
  ): PortfolioLiveResult =
    PortfolioLiveResult(
      equityCurve = curve,
      equityTimes = times,
      trades = broker.trades,
      stats = crquant.backtest.Analyzer.fromEquity(curve, broker.trades.map(t =>
        crquant.backtest.Trade(t.time, t.side, t.size, t.price, t.commission)
      )),
      halted = risk.halted,
      haltReason = risk.haltReason,
      tickCount = tickCount,
    )

  private def tradingDayOf(instant: Instant): java.time.LocalDate =
    instant.atZone(ZoneOffset.UTC).toLocalDate

  private def barsOnDay(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    feeds.flatMap { case (sym, ts) => ts.bars.find(_.time == day).map(sym -> _) }
