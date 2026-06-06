package crquant.sdk

import java.time.Instant

/** BigQuant schedule_function date_rule 子集 */
enum ScheduleDateRule:
  case EveryDay
  case WeekStart(offset: Int = 0)
  case WeekEnd(offset: Int = 0)
  case MonthStart(offset: Int = 0)
  case MonthEnd(offset: Int = 0)
  case EveryNDays(n: Int)

object ScheduleMatcher:

  def matches(rule: ScheduleDateRule, day: Instant, tradingDays: Vector[Instant]): Boolean =
    val idx = tradingDays.indexOf(day)
    if idx < 0 then false
    else rule match
      case ScheduleDateRule.EveryDay          => true
      case ScheduleDateRule.EveryNDays(n)     => idx % n.max(1) == 0
      case ScheduleDateRule.WeekStart(off)    => weekOffsetDays(tradingDays, off).contains(day)
      case ScheduleDateRule.WeekEnd(off)      => weekOffsetDays(tradingDays, -1 - off).contains(day)
      case ScheduleDateRule.MonthStart(off)   => monthOffsetDays(tradingDays, off).contains(day)
      case ScheduleDateRule.MonthEnd(off)     => monthOffsetDays(tradingDays, -1 - off).contains(day)

  private def weekOffsetDays(days: Vector[Instant], offset: Int): Set[Instant] =
    import java.time.temporal.IsoFields
    import java.time.ZoneOffset
    days
      .groupBy { t =>
        val d = t.atZone(ZoneOffset.UTC).toLocalDate
        (d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
      }
      .values
      .flatMap { week =>
        val sorted = week.sortBy(_.toEpochMilli)
        if offset >= 0 then sorted.lift(offset) else sorted.lift(sorted.length + offset)
      }
      .toSet

  private def monthOffsetDays(days: Vector[Instant], offset: Int): Set[Instant] =
    import java.time.ZoneOffset
    days
      .groupBy { t =>
        val d = t.atZone(ZoneOffset.UTC).toLocalDate
        (d.getYear, d.getMonthValue)
      }
      .values
      .flatMap { month =>
        val sorted = month.sortBy(_.toEpochMilli)
        if offset >= 0 then sorted.lift(offset) else sorted.lift(sorted.length + offset)
      }
      .toSet
