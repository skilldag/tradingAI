package crquant.selection

import crquant.backtest.Analyzer
import crquant.data.{AShareCostConfig, Bar, TimeSeries}
import java.time.Instant

object PortfolioBacktest:

  def run(
      feeds: Map[String, TimeSeries],
      topK: Int = 5,
      lookback: Int = 20,
      initialCash: Double = 100_000.0,
      cost: AShareCostConfig = AShareCostConfig.Default
  ): PortfolioBacktestResult =
    require(feeds.size >= 2, "portfolio backtest needs >= 2 symbols")
    val days    = unionTradingDays(feeds)
    val rebDays = RebalanceSchedule.monthlyFirstTradingDays(days).toSet
    val broker  = PortfolioBroker(initialCash, cost)
    val factor  = MomentumFactor(lookback)
    val equity  = Vector.newBuilder[Double]
    val log     = Vector.newBuilder[(Instant, Vector[String])]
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
        val scores = closeBars.flatMap { case (sym, bar) =>
          feeds.get(sym).flatMap(ts => factor.score(ts, bar.time).map(sym -> _))
        }
        val skipped = feeds.keys.filterNot(closeBars.contains).toSeq
        val ranked  = CrossSectionRank.rank(scores, topK, day, skipped, factor.name)
        targetNext = Some(ranked.top)

      val closePrices = closeBars.map { case (s, b) => s -> b.close }
      if closePrices.nonEmpty then equity += broker.equityAtClose(closePrices)
    }

    val curve = equity.result()
    PortfolioBacktestResult(
      equityCurve = curve,
      rebalanceLog = log.result(),
      trades = broker.trades,
      stats = Analyzer.fromEquity(curve, broker.trades)
    )

  private def unionTradingDays(feeds: Map[String, TimeSeries]): Vector[Instant] =
    feeds.values.flatMap(_.bars.map(_.time)).toSet.toVector.sortBy(_.toEpochMilli)

  private def openBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    feeds.flatMap { case (sym, ts) => barOn(ts, day).map(sym -> _) }

  private def closeBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    openBarsOn(feeds, day)

  private def barOn(ts: TimeSeries, day: Instant): Option[Bar] =
    ts.bars.find(_.time == day)
