package crquant.live

import crquant.data.Tick

/** 行情源（WebSocket 等实现此 trait） */
trait MarketFeed:
  def ticks: Iterator[Tick]
