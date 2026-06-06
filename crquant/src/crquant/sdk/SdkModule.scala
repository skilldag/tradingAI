package crquant.sdk

import crquant.research.ResearchRun
import crquant.workshop.{RunOverrides, StrategyCatalogEntry}
import java.nio.file.Path
import java.time.LocalDate

/** M/模块 — 选股、权重、交易 Facade（BigQuant M.* 对齐） */
object M:
  def rank(ctx: StrategyContext, factorId: FactorId, lookback: Int): RankResult =
    SdkRuntime(ctx).selection.rank(factorId, lookback)

  def rank(ctx: StrategyContext, factorId: String, lookback: Int): RankResult =
    FactorId.values.find(_.key == factorId.trim.toLowerCase) match
      case Some(id) => rank(ctx, id, lookback)
      case None     => RankResult(Vector.empty)

  def rankExpr(ctx: StrategyContext, exprId: String, lookback: Int): RankResult =
    SdkRuntime(ctx).selection.rankExpr(exprId, lookback)

  def loadWeights(ctx: StrategyContext, relativePath: String): Either[String, Unit] =
    SdkRuntime(ctx).loadWeights(relativePath)

  def weightsOn(ctx: StrategyContext, day: LocalDate): Option[Map[Symbol, Double]] =
    SdkRuntime(ctx).weights.weightsOn(day)

  def cash(ctx: StrategyContext): Double =
    SdkRuntime(ctx).account.cash

  def totalValue(ctx: StrategyContext): Double =
    SdkRuntime(ctx).account.totalValue

  def position(ctx: StrategyContext, symbol: Symbol): Option[Position] =
    SdkRuntime(ctx).account.position(symbol)

  object portfolio:
    def cash(ctx: StrategyContext): Double =
      SdkRuntime(ctx).account.cash

    def totalValue(ctx: StrategyContext): Double =
      SdkRuntime(ctx).account.totalValue

    def position(ctx: StrategyContext, symbol: Symbol): Option[Position] =
      SdkRuntime(ctx).account.position(symbol)

    def positions(ctx: StrategyContext): Map[Symbol, Position] =
      SdkRuntime(ctx).account.positions

  def generalFeatureExtractor(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      features: Seq[String],
      lookback: Int = 20,
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.generalFeatureExtractor(instruments, startDate, endDate, features, lookback)

  def filter(panel: FeaturePanel, expr: String): Either[String, ModuleData[FeaturePanel]] =
    MResearch.filter(panel, expr)

  def filter(panel: HistoryPanel, expr: String): Either[String, ModuleData[HistoryPanel]] =
    MResearch.filter(panel, expr)

  def rankCrossSection(
      panel: FeaturePanel,
      date: LocalDate,
      featureCol: String,
      topK: Int,
  ): RankResult =
    MResearch.rankCrossSection(panel, date, featureCol, topK)

  def derivedFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.derivedFeatureExtractor(inputData, features)

  def join(
      left: FeaturePanel,
      right: FeaturePanel,
      on: Seq[String] = Seq("date", "instrument"),
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.joinFeature(left, right, on)

  def joinHistory(
      left: HistoryPanel,
      right: HistoryPanel,
      on: Seq[String] = Seq("date", "instrument"),
  ): Either[String, ModuleData[HistoryPanel]] =
    MResearch.joinHistory(left, right, on)

  def transform(
      data: FeaturePanel,
      config: TransformConfig,
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.transform(data, config)

  def shift(
      panel: FeaturePanel,
      column: String,
      periods: Int,
      outputColumn: Option[String] = None,
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.shift(panel, column, periods, outputColumn)

  def userFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.userFeatureExtractor(inputData, features)

  def cached(
      namespace: String,
      params: Map[String, String],
  )(compute: => Either[String, ModuleData[FeaturePanel]]): Either[String, ModuleData[FeaturePanel]] =
    Mcached.apply(namespace, params)(compute)

  def cachedGeneralFeatureExtractor(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      features: Seq[String],
      lookback: Int = 20,
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.cachedGeneralFeatureExtractor(instruments, startDate, endDate, features, lookback)

  def cachedDerivedFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    MResearch.cachedDerivedFeatureExtractor(inputData, features)

  object trade:
    def rebalanceEqualWeight(ctx: StrategyContext, symbols: Seq[Symbol]): Unit =
      SdkRuntime(ctx).trade.rebalanceEqualWeight(symbols)

    def rebalanceToWeights(ctx: StrategyContext, weights: Map[Symbol, Double]): Unit =
      SdkRuntime(ctx).trade.rebalanceToWeights(weights)

    def order(
        ctx: StrategyContext,
        symbol: Symbol,
        qty: Int,
        limitPrice: Option[Double] = None,
    ): OrderId =
      SdkRuntime(ctx).trade.order(symbol, qty, limitPrice)

    def orderTarget(ctx: StrategyContext, symbol: Symbol, targetQty: Int): OrderId =
      SdkRuntime(ctx).trade.orderTarget(symbol, targetQty)

    def orderTargetPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId =
      SdkRuntime(ctx).trade.orderTargetPercent(symbol, pct)

    def orderTargetValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId =
      SdkRuntime(ctx).trade.orderTargetValue(symbol, value)

    def orderValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId =
      SdkRuntime(ctx).trade.orderValue(symbol, value)

    def orderPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId =
      SdkRuntime(ctx).trade.orderPercent(symbol, pct)

    def orderLots(ctx: StrategyContext, symbol: Symbol, lots: Int): OrderId =
      SdkRuntime(ctx).trade.orderLots(symbol, lots)

    def cancelOrder(ctx: StrategyContext, orderId: OrderId): Boolean =
      SdkRuntime(ctx).trade.cancelOrder(orderId)

    def openOrders(ctx: StrategyContext): Seq[SdkOrder] =
      SdkRuntime(ctx).orders.openOrders

    def orders(ctx: StrategyContext): Seq[SdkOrder] =
      SdkRuntime(ctx).orders.orders

    def trades(ctx: StrategyContext): Seq[SdkTrade] =
      SdkRuntime(ctx).orders.trades

    def order(ctx: StrategyContext, id: OrderId): Option[SdkOrder] =
      SdkRuntime(ctx).orders.order(id)

  object run:
    def backtest(
        root: Path,
        entry: StrategyCatalogEntry,
        source: String,
        overrides: RunOverrides,
        strategyId: String,
        isDefault: Boolean = false,
    ): Either[String, ResearchRun] =
      StrategySdkRunner.runBacktest(root, entry, source, overrides, strategyId, isDefault).map(_.run)

    def livePaper(
        root: Path,
        entry: StrategyCatalogEntry,
        source: String,
        overrides: RunOverrides,
        strategyId: String,
        isDefault: Boolean = false,
    ): Either[String, ResearchRun] =
      StrategySdkRunner.runLivePaper(root, entry, source, overrides, strategyId, isDefault).map(_.run)
