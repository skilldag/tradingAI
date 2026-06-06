package crquant.sdk

import crquant.data.TimeSeries
import java.time.{Instant, ZoneOffset}

/** 从 minuteFeeds 生成当日 tick 序列（按时间升序） */
object MinuteTickReplay:

  def ticksOnDay(day: Instant, minuteFeeds: Map[String, TimeSeries]): Vector[SdkTick] =
    if minuteFeeds.isEmpty then Vector.empty
    else
      val dayEnd = dayEndExclusive(day)
      minuteFeeds.flatMap { case (sym, ts) =>
        ts.bars.filter(b => !b.time.isBefore(day) && b.time.isBefore(dayEnd)).map { bar =>
          SdkTick(sym, bar.time, bar.close, bar.volume.toDouble)
        }
      }.toVector.sortBy(_.time.toEpochMilli)

  private def dayEndExclusive(day: Instant): Instant =
    day.atZone(ZoneOffset.UTC).toLocalDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant
