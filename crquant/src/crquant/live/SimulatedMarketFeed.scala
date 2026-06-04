package crquant.live

import crquant.data.{Bar, Tick, TimeSeries}

/** 由历史 K 线合成 tick 流，用于本地模拟 WebSocket */
object SimulatedMarketFeed:

  def fromSeries(series: TimeSeries, ticksPerBar: Int = 4): MarketFeed =
    fromBars(series.bars, ticksPerBar)

  def fromBars(bars: Vector[Bar], ticksPerBar: Int = 4): MarketFeed =
    require(ticksPerBar >= 1, "ticksPerBar must be >= 1")
    new MarketFeed:
      private val iter = bars.iterator.flatMap(barToTicks(_, ticksPerBar))
      def ticks: Iterator[Tick] = iter

  private def barToTicks(bar: Bar, n: Int): Vector[Tick] =
    if n == 1 then Vector(Tick(bar.time, bar.close, bar.volume / n))
    else
      val step = bar.volume / n
      (0 until n).map { i =>
        val ratio = i.toDouble / (n - 1).max(1)
        val px    = bar.low + (bar.high - bar.low) * ratio
        val t     = bar.time.plusMillis(i * 100L)
        Tick(t, px, step)
      }.toVector
