package crquant.selection

import crquant.data.TimeSeries
import java.time.Instant

trait Factor:
  def name: String
  def score(series: TimeSeries, asOf: Instant): Option[Double]
