package crquant.indicators

import crquant.data.TimeSeries

/** 链式指标：`closes.sma(5).ema(5)`；EMA 遇 NaN 窗口会延后起算 */
extension (data: Vector[Double])
  def sma(period: Int): Vector[Double]       = Indicators.sma(data, period)
  def ema(period: Int): Vector[Double]       = Indicators.ema(data, period)
  def rsi(period: Int): Vector[Double]       = Indicators.rsi(data, period)
  def macd(fast: Int = 12, slow: Int = 26, signal: Int = 9): Indicators.MacdResult =
    Indicators.macd(data, fast, slow, signal)
  def bollinger(period: Int, k: Double = 2.0): Indicators.BollingerBands =
    Indicators.bollinger(data, period, k)
  def rollingMaxDrawdown(period: Int): Vector[Double] =
    Indicators.rollingMaxDrawdown(data, period)

/** OHLC 指标；价格类请用 `ts.closes.sma(n)` 链式调用 */
extension (ts: TimeSeries)
  def atr(period: Int): Vector[Double] =
    Indicators.atr(
      ts.bars.map(_.high),
      ts.bars.map(_.low),
      ts.closes,
      period
    )
