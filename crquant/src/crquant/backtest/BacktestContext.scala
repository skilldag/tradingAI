package crquant.backtest

import crquant.data.TimeSeries

/** 策略运行时上下文 */
final class BacktestContext(val data: TimeSeries, val broker: ExecutionBroker):
  var barIndex: Int = 0

  def closes: Vector[Double] = data.closes
  def length: Int            = data.length
