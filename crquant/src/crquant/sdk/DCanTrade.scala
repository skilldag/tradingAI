package crquant.sdk

import java.time.{Instant, ZoneOffset}

/** BarData 可交易性 — BigQuant data.can_trade 对齐 */
object DCanTrade:

  def canTrade(data: BarData, symbol: Symbol): Boolean =
    data match
      case p: PortfolioBarData => p.canTrade(symbol)
      case _                     => hasValidQuote(data, symbol)

  def canTrade(data: BarData, symbols: Seq[Symbol]): Map[Symbol, Boolean] =
    symbols.map(s => s -> canTrade(data, s)).toMap

  def currentDt(data: BarData): java.time.LocalDate =
    data.currentTime.atZone(ZoneOffset.UTC).toLocalDate

  private def hasValidQuote(data: BarData, symbol: Symbol): Boolean =
    val o = data.current(symbol, BarField.Open)
    val h = data.current(symbol, BarField.High)
    val l = data.current(symbol, BarField.Low)
    val c = data.current(symbol, BarField.Close)
    val v = data.current(symbol, BarField.Volume)
    o.exists(!_.isNaN) && h.exists(!_.isNaN) && l.exists(!_.isNaN) &&
      c.exists(!_.isNaN) && v.exists(_ > 0)
