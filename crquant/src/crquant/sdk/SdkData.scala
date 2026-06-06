package crquant.sdk

import java.time.{Instant, LocalDate}

/** D/数据 — 只读 Facade（BigQuant D.* 对齐） */
object D:
  def instruments(ctx: StrategyContext): Seq[Symbol] =
    SdkRuntime(ctx).instruments

  def tradingDay(ctx: StrategyContext): LocalDate =
    SdkRuntime(ctx).calendar.tradingDay

  def tradingDayIndex(ctx: StrategyContext): Int =
    SdkRuntime(ctx).calendar.tradingDayIndex

  def isRebalanceDay(ctx: StrategyContext): Boolean =
    SdkRuntime(ctx).calendar.isRebalanceDay

  def prevTradingDay(ctx: StrategyContext, from: LocalDate): LocalDate =
    SdkRuntime(ctx).calendar.prevTradingDay(from)

  def prevTradingDay(ctx: StrategyContext): LocalDate =
    prevTradingDay(ctx, tradingDay(ctx))

  def nextTradingDay(ctx: StrategyContext, from: LocalDate): LocalDate =
    SdkRuntime(ctx).calendar.nextTradingDay(from)

  def nextTradingDay(ctx: StrategyContext): LocalDate =
    nextTradingDay(ctx, tradingDay(ctx))

  def current(data: BarData, symbol: Symbol, field: BarField): Option[Double] =
    data.current(symbol, field)

  def history(
      data: BarData,
      symbol: Symbol,
      field: BarField,
      count: Int,
      freq: Frequency = Frequency.Daily,
  ): Vector[Double] =
    data.history(symbol, field, count, freq)

  def currentTime(data: BarData): Instant =
    data.currentTime

  def canTrade(data: BarData, symbol: Symbol): Boolean =
    DCanTrade.canTrade(data, symbol)

  def canTrade(data: BarData, symbols: Seq[Symbol]): Map[Symbol, Boolean] =
    DCanTrade.canTrade(data, symbols)

  def currentDt(data: BarData): LocalDate =
    DCanTrade.currentDt(data)

  def tradingDays(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market = Market.CnStockA,
  ): Either[String, Seq[LocalDate]] =
    DDataHub.tradingDays(startDate, endDate, market)

  def instruments(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market = Market.CnStockA,
  ): Either[String, Seq[Symbol]] =
    DDataHub.instrumentsBulk(startDate, endDate, market)

  def historyData(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String] = Seq("open", "high", "low", "close", "volume"),
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, HistoryPanel] =
    DDataHub.historyData(instruments, startDate, endDate, fields, frequency, groupedByInstrument)

  def features(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String],
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, FeaturePanel] =
    DDataHub.features(instruments, startDate, endDate, fields, frequency, groupedByInstrument)

  def factorValues(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      factorId: String,
      lookback: Int = 20,
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, FeaturePanel] =
    DDataHub.factorValues(
      instruments,
      startDate,
      endDate,
      factorId,
      lookback,
      frequency,
      groupedByInstrument,
    )
