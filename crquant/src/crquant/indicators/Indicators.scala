package crquant.indicators

import crquant.data.TimeSeries

/** 技术指标（窗口不足为 NaN，惯例对齐 TA-Lib） */
object Indicators:

  final case class MacdResult(macd: Vector[Double], signal: Vector[Double], hist: Vector[Double])

  final case class BollingerBands(
      upper: Vector[Double],
      mid: Vector[Double],
      lower: Vector[Double]
  )

  def sma(data: Vector[Double], period: Int): Vector[Double] =
    require(period > 0, "period must be positive")
    data.indices.map { i =>
      if i < period - 1 then Double.NaN
      else meanSlice(data, i - period + 1, i + 1)
    }.toVector

  def ema(data: Vector[Double], period: Int): Vector[Double] =
    require(period > 0, "period must be positive")
    val alpha = 2.0 / (period + 1)
    var acc   = Vector.fill(data.length)(Double.NaN)
    var emaVal = Double.NaN
    var i      = 0
    while i < data.length do
      val from = i - period + 1
      if i >= period - 1 && from >= 0 && !sliceHasNaN(data, from, i + 1) then
        emaVal =
          if emaVal.isNaN then meanSlice(data, from, i + 1)
          else alpha * data(i) + (1.0 - alpha) * emaVal
        acc = acc.updated(i, emaVal)
      else if data(i).isNaN then emaVal = Double.NaN
      i += 1
    acc

  def rsi(data: Vector[Double], period: Int): Vector[Double] =
    require(period > 0, "period must be positive")
    val n = data.length
    if n <= period then return Vector.fill(n)(Double.NaN)
    val out = Vector.fill(n)(Double.NaN)
    var avgGain = 0.0
    var avgLoss = 0.0
    var i       = 1
    while i <= period do
      val d = data(i) - data(i - 1)
      if d >= 0 then avgGain += d else avgLoss -= d
      i += 1
    avgGain /= period
    avgLoss /= period
    val rs0 = if avgLoss == 0.0 then Double.PositiveInfinity else avgGain / avgLoss
    var acc = out.updated(period, 100.0 - 100.0 / (1.0 + rs0))
    var j   = period + 1
    while j < n do
      val d    = data(j) - data(j - 1)
      val gain = if d > 0 then d else 0.0
      val loss = if d < 0 then -d else 0.0
      avgGain = (avgGain * (period - 1) + gain) / period
      avgLoss = (avgLoss * (period - 1) + loss) / period
      val rs  = if avgLoss == 0.0 then Double.PositiveInfinity else avgGain / avgLoss
      acc = acc.updated(j, 100.0 - 100.0 / (1.0 + rs))
      j += 1
    acc

  def macd(
      data: Vector[Double],
      fast: Int = 12,
      slow: Int = 26,
      signalPeriod: Int = 9
  ): MacdResult =
    val fastEma = ema(data, fast)
    val slowEma = ema(data, slow)
    val line    = fastEma.zip(slowEma).map { case (f, s) =>
      if f.isNaN || s.isNaN then Double.NaN else f - s
    }
    val sig  = ema(line, signalPeriod)
    val hist = line.zip(sig).map { case (m, s) =>
      if m.isNaN || s.isNaN then Double.NaN else m - s
    }
    MacdResult(line, sig, hist)

  def bollinger(data: Vector[Double], period: Int, k: Double = 2.0): BollingerBands =
    val mid = sma(data, period)
    val upper = data.indices.map { i =>
      if i < period - 1 then Double.NaN
      else
        val m = mid(i)
        val std = sampleStd(data, i - period + 1, i + 1)
        m + k * std
    }.toVector
    val lower = data.indices.map { i =>
      if i < period - 1 then Double.NaN
      else mid(i) - k * sampleStd(data, i - period + 1, i + 1)
    }.toVector
    BollingerBands(upper, mid, lower)

  def atr(high: Vector[Double], low: Vector[Double], close: Vector[Double], period: Int): Vector[Double] =
    require(high.length == low.length && low.length == close.length)
    val tr = trueRange(high, low, close)
    wilderSmooth(tr, period)

  def rollingMaxDrawdown(prices: Vector[Double], period: Int): Vector[Double] =
    require(period > 0)
    prices.indices.map { i =>
      if i < period - 1 then Double.NaN
      else windowMaxDrawdown(prices, i - period + 1, i + 1)
    }.toVector

  def fromClose(series: TimeSeries, period: Int)(f: (Vector[Double], Int) => Vector[Double]): Vector[Double] =
    f(series.closes, period)

  private def sliceHasNaN(data: Vector[Double], from: Int, until: Int): Boolean =
    var j = from
    while j < until do
      if data(j).isNaN then return true
      j += 1
    false

  private def meanSlice(data: Vector[Double], from: Int, until: Int): Double =
    var sum = 0.0
    var i   = from
    while i < until do
      sum += data(i)
      i += 1
    sum / (until - from)

  private def sampleStd(data: Vector[Double], from: Int, until: Int): Double =
    val n = until - from
    if n < 2 then 0.0
    else
      val mean = meanSlice(data, from, until)
      var varSum = 0.0
      var i      = from
      while i < until do
        val d = data(i) - mean
        varSum += d * d
        i += 1
      math.sqrt(varSum / (n - 1))

  private def trueRange(high: Vector[Double], low: Vector[Double], close: Vector[Double]): Vector[Double] =
    close.indices.map { i =>
      if i == 0 then high(i) - low(i)
      else
        val hl = high(i) - low(i)
        val hc = math.abs(high(i) - close(i - 1))
        val lc = math.abs(low(i) - close(i - 1))
        math.max(hl, math.max(hc, lc))
    }.toVector

  private def wilderSmooth(data: Vector[Double], period: Int): Vector[Double] =
    val n = data.length
    if n < period then return Vector.fill(n)(Double.NaN)
    val out = Vector.fill(n)(Double.NaN)
    var sum = 0.0
    var i   = 0
    while i < period do
      sum += data(i)
      i += 1
    var smoothed = sum / period
    var acc      = out.updated(period - 1, smoothed)
    var j        = period
    while j < n do
      smoothed = (smoothed * (period - 1) + data(j)) / period
      acc = acc.updated(j, smoothed)
      j += 1
    acc

  private def windowMaxDrawdown(prices: Vector[Double], from: Int, until: Int): Double =
    var peak  = prices(from)
    var maxDd = 0.0
    var i     = from
    while i < until do
      val p = prices(i)
      peak = math.max(peak, p)
      maxDd = math.max(maxDd, (peak - p) / peak)
      i += 1
    maxDd
