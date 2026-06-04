package crquant.selection

import crquant.data.TimeSeries
import java.time.Instant

final case class MomentumFactor(lookbackDays: Int = 20) extends Factor:

  def name: String = s"momentum$lookbackDays"

  def score(series: TimeSeries, asOf: Instant): Option[Double] =
    val bars = series.bars
    val idx  = bars.indexWhere(_.time == asOf)
    if idx < 0 || idx < lookbackDays then None
    else
      val c0 = bars(idx - lookbackDays).close
      val c1 = bars(idx).close
      if c0 <= 0 then None else Some(c1 / c0 - 1.0)
