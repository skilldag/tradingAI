package crquant.selection

import java.time.{Instant, ZoneOffset}

object RebalanceSchedule:

  /** 已排序交易日中，每月首个交易日 */
  def monthlyFirstTradingDays(sortedDays: Vector[Instant]): Vector[Instant] =
    val seen = scala.collection.mutable.Set.empty[(Int, Int)]
    sortedDays.filter { t =>
      val d   = t.atZone(ZoneOffset.UTC).toLocalDate
      val key = (d.getYear, d.getMonthValue)
      if seen.contains(key) then false
      else seen.add(key); true
    }
