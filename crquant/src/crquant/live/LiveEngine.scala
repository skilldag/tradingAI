package crquant.live

import crquant.backtest.{Analyzer, BacktestContext, Strategy}
import crquant.data.{Bar, Tick, TimeSeries}

object LiveEngine:

  def run(
      history: TimeSeries,
      feed: MarketFeed,
      strategy: Strategy,
      initialCash: Double = 100_000.0,
      commissionRate: Double = 0.001,
      risk: RiskMonitor = RiskMonitor(100_000.0),
      alerts: AlertSink = LogAlertSink,
      barBucket: java.time.Duration = java.time.Duration.ofDays(1)
  ): LiveResult =
    val broker     = crquant.backtest.Broker(initialCash, commissionRate)
    val ctx        = BacktestContext(history, broker)
    val aggregator = BarAggregator(barBucket)
    val buffer     = TickRingBuffer(1024)
    val equity     = scala.collection.mutable.ArrayBuffer.empty[Double]

    strategy.init(ctx)
    val t0 = history.bars.headOption.map(_.time).getOrElse(java.time.Instant.EPOCH)
    risk.check(initialCash, t0)

    var tickIdx = 0
    var barIdx  = 0
    val it      = feed.ticks
    while it.hasNext && !risk.halted do
      val tick = it.next()
      buffer.append(tick)
      broker.fillAtTick(tick)
      ctx.barIndex = tickIdx
      strategy.onTick(tickIdx, tickToBar(tick))

      aggregator.onTick(tick).foreach { completed =>
        ctx.barIndex = barIdx
        strategy.onBar(barIdx, completed)
        barIdx += 1
      }

      val eq = broker.equityAtTick(tick)
      equity += eq
      risk.check(eq, tick.time)
      if risk.halted then risk.haltReason.foreach(alerts.alert)
      tickIdx += 1

    finalize(equity, broker, risk, tickIdx)

  private def finalize(
      equity: scala.collection.mutable.ArrayBuffer[Double],
      broker: crquant.backtest.Broker,
      risk: RiskMonitor,
      tickCount: Int
  ): LiveResult =
    val curve = equity.toVector
    LiveResult(
      equityCurve = curve,
      trades = broker.trades,
      stats = Analyzer.fromEquity(curve, broker.trades),
      halted = risk.halted,
      haltReason = risk.haltReason,
      tickCount = tickCount
    )

  private def tickToBar(tick: Tick): Bar =
    Bar(tick.time, tick.price, tick.price, tick.price, tick.price, tick.size)
