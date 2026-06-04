package crquant.live

import java.time.Instant

/** 回撤与单日亏损风控 */
final class RiskMonitor(
    initialEquity: Double,
    maxDrawdownPct: Double = 0.15,
    maxDailyLossPct: Double = 0.05
):
  private var peakEquity   = initialEquity
  private var dayStartEq   = initialEquity
  private var currentDay: Option[Instant] = None
  private var _halted      = false
  private var _haltReason: Option[String] = None

  def halted: Boolean = _halted
  def haltReason: Option[String] = _haltReason

  def check(equity: Double, time: Instant): Unit =
    if _halted then return
    val day = time.truncatedTo(java.time.temporal.ChronoUnit.DAYS)
    currentDay match
      case None =>
        currentDay = Some(day)
        dayStartEq = equity
      case Some(d) if d != day =>
        currentDay = Some(day)
        dayStartEq = equity
      case _ => ()

    peakEquity = math.max(peakEquity, equity)
    val dd = if peakEquity > 0 then (peakEquity - equity) / peakEquity else 0.0
    val dayLoss =
      if dayStartEq > 0 then (dayStartEq - equity) / dayStartEq else 0.0

    if dd > maxDrawdownPct then
      _halted = true
      _haltReason = Some(f"max drawdown breached: ${dd * 100}%.2f%%")
    else if dayLoss > maxDailyLossPct then
      _halted = true
      _haltReason = Some(f"daily loss breached: ${dayLoss * 100}%.2f%%")
