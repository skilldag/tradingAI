package crquant.selection

import java.time.{Instant, ZoneOffset}
import java.time.temporal.IsoFields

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

  /** 每周首个交易日（ISO week） */
  def weeklyFirstTradingDays(sortedDays: Vector[Instant]): Vector[Instant] =
    val seen = scala.collection.mutable.Set.empty[(Int, Int)]
    sortedDays.filter { t =>
      val d   = t.atZone(ZoneOffset.UTC).toLocalDate
      val key = (d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
      if seen.contains(key) then false
      else seen.add(key); true
    }

  /** 每 n 个交易日（含首日） */
  def everyNDays(sortedDays: Vector[Instant], n: Int): Vector[Instant] =
    val step = n.max(1)
    sortedDays.zipWithIndex.filter { case (_, i) => i % step == 0 }.map(_._1)

  /** 解析 `params.rebalance`：`monthly_first` | `weekly_first` | `every_n_days:5` */
  def rebalanceDays(spec: String, sortedDays: Vector[Instant]): Set[Instant] =
    val s = spec.trim.toLowerCase.replace(' ', '_')
    val days = s match
      case "monthly_first" => monthlyFirstTradingDays(sortedDays)
      case "weekly_first"  => weeklyFirstTradingDays(sortedDays)
      case x if x.startsWith("every_n_days:") =>
        val n = x.stripPrefix("every_n_days:").trim.toIntOption.filter(_ > 0).getOrElse(5)
        everyNDays(sortedDays, n)
      case _ => monthlyFirstTradingDays(sortedDays)
    days.toSet
