package crquant.live

import crquant.data.{Bar, Tick}
import java.time.{Duration, Instant}

/** 将 tick 聚合为固定时长 K 线 */
final class BarAggregator(bucket: Duration):

  private var current: Option[Bar] = None

  def onTick(tick: Tick): Option[Bar] =
    val bucketStart = truncate(tick.time)
    current match
      case None =>
        current = Some(openBar(bucketStart, tick))
        None
      case Some(bar) if bar.time == bucketStart =>
        current = Some(merge(bar, tick))
        None
      case Some(bar) =>
        val completed = bar
        current = Some(openBar(bucketStart, tick))
        Some(completed)

  private def truncate(t: Instant): Instant =
    val sec = bucket.getSeconds
    if sec <= 0 then t
    else Instant.ofEpochSecond(t.getEpochSecond - t.getEpochSecond % sec)

  private def openBar(bucketTime: Instant, tick: Tick): Bar =
    Bar(bucketTime, tick.price, tick.price, tick.price, tick.price, tick.size)

  private def merge(bar: Bar, tick: Tick): Bar =
    Bar(
      time = bar.time,
      open = bar.open,
      high = math.max(bar.high, tick.price),
      low = math.min(bar.low, tick.price),
      close = tick.price,
      volume = bar.volume + tick.size
    )
