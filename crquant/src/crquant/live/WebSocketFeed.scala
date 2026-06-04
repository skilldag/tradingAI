package crquant.live

import crquant.data.Tick

/** 真实 WebSocket 行情（TODO: 对接 Binance/CTP 等） */
trait WebSocketFeed extends MarketFeed

object WebSocketFeed:
  /** 占位：尚未实现，请使用 `SimulatedMarketFeed` */
  def connect(url: String): WebSocketFeed =
    throw new UnsupportedOperationException(
      s"WebSocketFeed not implemented for $url — use SimulatedMarketFeed for paper trading"
    )

  def stubEmpty: MarketFeed = new MarketFeed:
    def ticks: Iterator[Tick] = Iterator.empty
