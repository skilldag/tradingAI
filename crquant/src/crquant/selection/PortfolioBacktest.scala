package crquant.selection

import crquant.backtest.Analyzer
import crquant.data.{AShareCostConfig, Bar, TimeSeries}
import crquant.workshop.EngineRegistry
import java.time.Instant

object PortfolioBacktest:

  def run(
      feeds: Map[String, TimeSeries],
      topK: Int = 5,
      lookback: Int = 20,
      factorId: String = "momentum",
      initialCash: Double = 100_000.0,
      cost: AShareCostConfig = AShareCostConfig.Default,
      universeOn: Option[Instant => Set[String]] = None
  ): PortfolioBacktestResult =
    require(feeds.size >= 2, "portfolio backtest needs >= 2 symbols")
    val days    = unionTradingDays(feeds)
    val rebDays = RebalanceSchedule.monthlyFirstTradingDays(days).toSet
    val broker  = PortfolioBroker(initialCash, cost)
    val factor  = EngineRegistry.buildFactor(factorId, Map("lookbackDays" -> lookback))
      .fold(err => throw new IllegalArgumentException(err), identity)
    val equity   = Vector.newBuilder[Double]
    val eqTimes  = Vector.newBuilder[Instant]
    val log      = Vector.newBuilder[(Instant, Vector[String])]
    var targetNext: Option[Vector[String]] = None

    days.foreach { day =>
      val openBars  = openBarsOn(feeds, day)
      val closeBars = closeBarsOn(feeds, day)

      targetNext match
        case Some(target) =>
          if openBars.nonEmpty then
            broker.executeRebalance(target, openBars, topK)
            log += day -> target
          targetNext = None
        case None => ()

      if rebDays.contains(day) && closeBars.nonEmpty then
        val allowed = universeOn.map(_(day)).getOrElse(feeds.keySet)
        val scores = closeBars
          .filter { case (sym, _) => allowed.contains(sym) }
          .flatMap { case (sym, bar) =>
            feeds.get(sym).flatMap(ts => factor.score(ts, bar.time).map(sym -> _))
          }
        val skipped = allowed.toSeq.filterNot(closeBars.contains)
        val ranked  = CrossSectionRank.rank(scores, topK, day, skipped, factor.name)
        targetNext = Some(ranked.top)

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
      stats = Analyzer.fromEquity(curve, broker.trades.map(t => crquant.backtest.Trade(t.time, t.side, t.size, t.price, t.commission)))
    )

  private def unionTradingDays(feeds: Map[String, TimeSeries]): Vector[Instant] =
    feeds.values.flatMap(_.bars.map(_.time)).toSet.toVector.sortBy(_.toEpochMilli)

  private def openBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    feeds.flatMap { case (sym, ts) => barOn(ts, day).map(sym -> _) }

  private def closeBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    openBarsOn(feeds, day)

  private def barOn(ts: TimeSeries, day: Instant): Option[Bar] =
    ts.bars.find(_.time == day)
