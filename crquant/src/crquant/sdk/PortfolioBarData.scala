package crquant.sdk

import crquant.data.{Bar, TimeSeries}
import java.time.{Instant, ZoneOffset}

/** 组合回测行情视图 — 日 K 主循环 + 可选分钟 history */
final class PortfolioBarData(
    private val feeds: Map[String, TimeSeries],
    private val minuteFeeds: Map[String, TimeSeries],
    private var day: Option[Instant],
    private var tickTime: Option[Instant] = None,
) extends BarData:

  def setDay(instant: Instant): Unit =
    day = Some(instant)
    tickTime = None

  def setTickTime(instant: Instant): Unit = tickTime = Some(instant)

  def clearTickTime(): Unit = tickTime = None

  def currentTime: Instant =
    tickTime.orElse(day).getOrElse(Instant.EPOCH)

  def canTrade(symbol: Symbol): Boolean =
    barOn(symbol) match
      case None => false
      case Some(b) =>
        !b.open.isNaN && !b.high.isNaN && !b.low.isNaN && !b.close.isNaN && b.volume > 0

  def current(symbol: Symbol, field: BarField): Option[Double] =
    barOn(symbol).flatMap(b => fieldValue(b, field))

  def history(
      symbol: Symbol,
      field: BarField,
      count: Int,
      freq: Frequency,
  ): Vector[Double] =
    freq match
      case Frequency.Daily  => historyDaily(symbol, field, count)
      case Frequency.Minute => historyMinute(symbol, field, count)

  private def historyDaily(symbol: Symbol, field: BarField, count: Int): Vector[Double] =
    day match
      case None => Vector.empty
      case Some(d) =>
        feeds.get(symbol).toVector.flatMap { ts =>
          val idx = ts.bars.indexWhere(_.time == d)
          if idx < 0 then Vector.empty
          else
            val from = (idx - count + 1).max(0)
            ts.bars.slice(from, idx + 1).flatMap(b => fieldValue(b, field)).toVector
        }

  private def historyMinute(symbol: Symbol, field: BarField, count: Int): Vector[Double] =
    day match
      case None => Vector.empty
      case Some(d) =>
        minuteFeeds.get(symbol).toVector.flatMap { ts =>
          val dayEnd = d.atZone(ZoneOffset.UTC).toLocalDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant
          val dayBars = ts.bars.filter(b => !b.time.isBefore(d) && b.time.isBefore(dayEnd))
          dayBars.takeRight(count.max(0)).flatMap(b => fieldValue(b, field)).toVector
        }

  private def barOn(symbol: Symbol): Option[Bar] =
    tickTime match
      case Some(tt) =>
        minuteFeeds.get(symbol).flatMap(_.at(tt)).orElse(dailyBarOn(symbol))
      case None =>
        dailyBarOn(symbol)

  private def dailyBarOn(symbol: Symbol): Option[Bar] =
    for
      d <- day
      ts <- feeds.get(symbol)
      b  <- ts.bars.find(_.time == d)
    yield b

  private def fieldValue(bar: Bar, field: BarField): Option[Double] =
    field match
      case BarField.Open   => Some(bar.open)
      case BarField.High   => Some(bar.high)
      case BarField.Low    => Some(bar.low)
      case BarField.Close  => Some(bar.close)
      case BarField.Volume => Some(bar.volume.toDouble)
