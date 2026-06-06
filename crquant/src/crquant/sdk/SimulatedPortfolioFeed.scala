package crquant.sdk

import crquant.data.TimeSeries
import crquant.live.SimulatedMarketFeed

/** 多标的合成 tick 流 — 用于 Live 纸面交易回放 */
object SimulatedPortfolioFeed:

  def ticks(
      feeds: Map[String, TimeSeries],
      minuteFeeds: Map[String, TimeSeries],
      ticksPerBar: Int = 4,
  ): Vector[SdkTick] =
    feeds.keys.toVector.flatMap { sym =>
      val series = minuteFeeds.getOrElse(sym, feeds(sym))
      SimulatedMarketFeed.fromSeries(series, ticksPerBar).ticks.map { t =>
        SdkTick(sym, t.time, t.price, t.size)
      }
    }.sortBy(_.time.toEpochMilli)
