package crquant.backtest

import crquant.data.{AShareCostConfig, TimeSeries}

object Cerebro:

  def run(
      data: TimeSeries,
      strategy: Strategy,
      initialCash: Double = 100_000.0,
      commissionRate: Double = 0.001,
      cost: Option[AShareCostConfig] = None,
      useAShareRules: Boolean = false
  ): BacktestResult =
    val broker =
      if useAShareRules then AShareBroker(initialCash, cost.getOrElse(AShareCostConfig.Default))
      else Broker(initialCash, commissionRate)
    val ctx    = BacktestContext(data, broker)
    strategy.init(ctx)

    val equity = Vector.newBuilder[Double]
    val bars   = data.bars

    var i = 0
    while i < bars.length do
      val bar = bars(i)
      if i > 0 then broker.fillAtOpen(bar)
      ctx.barIndex = i
      strategy.onBar(i, bar)
      equity += broker.equityAtClose(bar)
      i += 1

    val curve = equity.result()
    BacktestResult(
      equityCurve = curve,
      trades = broker.trades,
      stats = Analyzer.fromEquity(curve, broker.trades)
    )
