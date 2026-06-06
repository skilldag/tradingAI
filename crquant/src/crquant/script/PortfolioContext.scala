package crquant.script

import java.time.Instant

/** 脚本 rank 结果包装 */
final class ScriptRankResult private (private val symbols: Vector[String]):
  def top(k: Int): Vector[String] = symbols.take(k.max(0))

object ScriptRankResult:
  def apply(symbols: Vector[String]): ScriptRankResult = new ScriptRankResult(symbols)

/** 回测日行情视图（R1 占位） */
final class ScriptBarData:
  def current(symbol: String, field: String): Option[Double] = None

/** 脚本 ctx — 对接 PortfolioBacktest 能力 */
final class PortfolioContext(
    var pool: String = "watchlist",
    var topK: Int = 10,
    var lookback: Int = 20,
    var rebalance: String = "monthly_first",
):
  private var rebalanceDays: Set[Instant]                 = Set.empty
  private var currentDay: Option[Instant]               = None
  private var targetNext: Option[Vector[String]]         = None
  private var feedsKeys: Set[String]                      = Set.empty
  private var rankFn: (String, Int) => ScriptRankResult = (_, _) => ScriptRankResult(Vector.empty)

  def bindRuntime(
      rebalanceDays: Set[Instant],
      rank: (String, Int) => ScriptRankResult,
      universe: Set[String],
  ): Unit =
    this.rebalanceDays = rebalanceDays
    this.rankFn = rank
    this.feedsKeys = universe

  def setDay(day: Instant): Unit =
    currentDay = Some(day)

  def currentDayOpt: Option[Instant] = currentDay

  def isRebalanceDay(): Boolean =
    currentDay.exists(rebalanceDays.contains)

  def rank(factorId: String, lookbackDays: Int = lookback): ScriptRankResult =
    rankFn(factorId, lookbackDays)

  def scheduleRebalance(symbols: Vector[String]): Unit =
    targetNext = Some(symbols)

  def consumeTarget(): Option[Vector[String]] =
    val t = targetNext
    targetNext = None
    t

  def setField(name: String, value: Any): Either[String, Unit] = name match
    case "pool"      => pool = value.toString; Right(())
    case "top_k"     => asInt(value).toRight("top_k 须为整数").map(v => topK = v)
    case "lookback"  => asInt(value).toRight("lookback 须为整数").map(v => lookback = v)
    case "rebalance" => rebalance = value.toString; Right(())
    case other       => Left(s"ctx 未知字段: $other")

  private def asInt(value: Any): Option[Int] = value match
    case i: Int => Some(i)
    case _      => None

object PortfolioContext:
  val AllowedFields: Set[String] = Set("pool", "top_k", "lookback", "rebalance")
