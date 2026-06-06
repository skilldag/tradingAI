package crquant.sdk

import crquant.selection.PortfolioBroker
import java.nio.file.Path
import java.time.{Instant, LocalDate, ZoneOffset}
import scala.collection.mutable

/** SDK Context 实现 — 对接 PortfolioBroker 与 rank 回调 */
final class PortfolioStrategyContext(
    val params: StrategyParams = StrategyParams(),
    val config: RunConfig = RunConfig(),
    val runMode: RunMode = RunMode.Backtest,
) extends StrategyContext with StrategyRuntime:

  private var rebalanceDays: Set[Instant] = Set.empty
  private var tradingDays: Vector[Instant] = Vector.empty
  private var currentDay: Option[Instant] = None
  private var tickInstant: Option[Instant] = None
  private var brokerOpt: Option[PortfolioBroker] = None
  private var tradeGatewayOpt: Option[PortfolioTradeGateway] = None
  private var lastClosePrices: Map[Symbol, Double] = Map.empty
  private var rankFn: (FactorId, Int) => RankResult = (_, _) => RankResult(Vector.empty)
  private var rankExprFn: (String, Int) => RankResult = (_, _) => RankResult(Vector.empty)
  private var universe: Set[Symbol] = Set.empty
  private var weightTableOpt: Option[WeightTable] = None
  private var dataRootOpt: Option[Path] = None
  private var strategyIdForLog: String = "sdk"
  private val scheduledFns = scala.collection.mutable.ArrayBuffer.empty[(ScheduleDateRule, (StrategyContext, BarData) => Unit)]

  val userStore: mutable.Map[String, Any] = mutable.Map.empty
  val options: mutable.Map[String, Any]   = mutable.Map.empty

  private var startDateVal: LocalDate = LocalDate.ofEpochDay(0)
  private var endDateVal: LocalDate   = LocalDate.ofEpochDay(0)

  private val calendarImpl = new CalendarApi:
    def tradingDay: LocalDate =
      currentDay.map(toLocalDate).getOrElse(LocalDate.ofEpochDay(0))

    def tradingDayIndex: Int =
      currentDay.flatMap(d => tradingDays.indexOption(d)).getOrElse(-1)

    def isRebalanceDay: Boolean =
      currentDay.exists(rebalanceDays.contains)

    def prevTradingDay(from: LocalDate): LocalDate =
      stepTradingDay(from, -1)

    def nextTradingDay(from: LocalDate): LocalDate =
      stepTradingDay(from, 1)

  private val accountImpl = new AccountApi:
    def cash: Double =
      brokerOpt.map(_.cashBalance).getOrElse(config.initialCash)

    def totalValue: Double =
      brokerOpt match
        case None    => config.initialCash
        case Some(b) => b.equityAtClose(lastClosePrices)

    def positions: Map[Symbol, Position] =
      brokerOpt match
        case None => Map.empty
        case Some(b) =>
          b.positions.map { case (sym, qty) =>
            val px = lastClosePrices.getOrElse(sym, 0.0)
            sym -> Position(sym, qty, avgCost = b.avgCost(sym), marketValue = qty * px)
          }

    def position(symbol: Symbol): Option[Position] = positions.get(symbol)

  private val tradeImpl = new TradeApi:
    def rebalanceEqualWeight(symbols: Seq[Symbol]): Unit = gateway.rebalanceEqualWeight(symbols)
    def rebalanceToWeights(weights: Map[Symbol, Double]): Unit = gateway.rebalanceToWeights(weights)
    def order(symbol: Symbol, qty: Int, limitPrice: Option[Double]): OrderId =
      gateway.order(symbol, qty, limitPrice)
    def orderTarget(symbol: Symbol, targetQty: Int): OrderId =
      gateway.orderTarget(symbol, targetQty)
    def orderTargetPercent(symbol: Symbol, pct: Double): OrderId =
      gateway.orderTargetPercent(symbol, pct)
    def orderTargetValue(symbol: Symbol, value: Double): OrderId =
      gateway.orderTargetValue(symbol, value)
    def orderValue(symbol: Symbol, value: Double): OrderId =
      gateway.orderValue(symbol, value)
    def orderPercent(symbol: Symbol, pct: Double): OrderId =
      gateway.orderPercent(symbol, pct)
    def orderLots(symbol: Symbol, lots: Int): OrderId =
      gateway.orderLots(symbol, lots)
    def cancelOrder(orderId: OrderId): Boolean =
      gateway.cancelOrder(orderId)

  private val ordersImpl = new OrderQueryApi:
    def openOrders: Seq[SdkOrder] = gateway.openOrders
    def orders: Seq[SdkOrder]     = gateway.orders
    def trades: Seq[SdkTrade]     = gateway.trades
    def order(id: OrderId): Option[SdkOrder] = gateway.order(id)

  private val selectionImpl = new SelectionApi:
    def rank(factorId: FactorId, lookback: Int): RankResult =
      rankFn(factorId, lookback)
    def rankExpr(exprId: String, lookback: Int): RankResult =
      rankExprFn(exprId, lookback)

  private val weightsImpl = new WeightTableApi:
    def weightsOn(day: LocalDate): Option[Map[Symbol, Double]] =
      weightTableOpt.flatMap(_.weightsOn(day))

  def calendar: CalendarApi = calendarImpl
  def account: AccountApi = accountImpl
  def trade: TradeApi = tradeImpl
  def orders: OrderQueryApi = ordersImpl
  def selection: SelectionApi = selectionImpl
  def weights: WeightTableApi = weightsImpl

  def instruments: Seq[Symbol] = universe.toSeq.sorted

  def startDate: LocalDate = startDateVal

  def endDate: LocalDate = endDateVal

  def setDateRange(start: LocalDate, end: LocalDate): Unit =
    startDateVal = start
    endDateVal = end

  override def setInstruments(symbols: Seq[Symbol]): Unit =
    universe = symbols.toSet

  def addSchedule(rule: ScheduleDateRule, fn: (StrategyContext, BarData) => Unit): Unit =
    scheduledFns += ((rule, fn))

  private[sdk] def runScheduled(barData: BarData): Unit =
    currentDay.foreach { day =>
      scheduledFns.foreach { case (rule, fn) =>
        if ScheduleMatcher.matches(rule, day, tradingDays) then fn(this, barData)
      }
    }

  def loadWeights(relativePath: String): Either[String, Unit] =
    dataRootOpt match
      case None => Left("data root not configured")
      case Some(root) =>
        WeightTable.loadRelative(root, relativePath).map { wt =>
          weightTableOpt = Some(wt)
          ()
        }

  private var runLogLines: Vector[String] = Vector.empty

  def log(msg: String): Unit =
    runLogLines = runLogLines :+ msg

  /** 取本次 run 累积的 log 并清空缓冲 */
  def takeRunLog(): Vector[String] =
    val lines = runLogLines
    runLogLines = Vector.empty
    lines

  def setDataRoot(root: Path, strategyId: String): Unit =
    dataRootOpt = Some(root)
    strategyIdForLog = strategyId

  private[sdk] def plotConfig: Option[(Path, String)] =
    dataRootOpt.map(_ -> strategyIdForLog)

  def initTradeGateway(onOrder: SdkOrder => Unit): Unit =
    tradeGatewayOpt = Some(new PortfolioTradeGateway(this, onOrder))

  def tradeGateway: PortfolioTradeGateway =
    tradeGatewayOpt.getOrElse(throw new IllegalStateException("trade gateway not initialized"))

  def brokerOrThrow: PortfolioBroker =
    brokerOpt.getOrElse(throw new IllegalStateException("broker not bound"))

  def bindRuntime(
      days: Vector[Instant],
      rebalanceDays: Set[Instant],
      rank: (FactorId, Int) => RankResult,
      rankExpr: (String, Int) => RankResult,
      universe: Set[Symbol],
      broker: PortfolioBroker,
  ): Unit =
    this.tradingDays = days
    this.rebalanceDays = rebalanceDays
    this.rankFn = rank
    this.rankExprFn = rankExpr
    this.universe = universe
    this.brokerOpt = Some(broker)

  def setDay(day: Instant): Unit =
    currentDay = Some(day)
    tickInstant = None

  def setTickInstant(instant: Instant): Unit = tickInstant = Some(instant)

  def clearTickInstant(): Unit = tickInstant = None

  def currentInstant: Option[Instant] = tickInstant.orElse(currentDay)

  def updateClosePrices(prices: Map[Symbol, Double]): Unit =
    lastClosePrices = prices

  def updateMarkPrice(symbol: Symbol, price: Double): Unit =
    lastClosePrices = lastClosePrices.updated(symbol, price)

  private def gateway: PortfolioTradeGateway = tradeGateway

  private def toLocalDate(instant: Instant): LocalDate =
    instant.atZone(ZoneOffset.UTC).toLocalDate

  private def stepTradingDay(from: LocalDate, delta: Int): LocalDate =
    val idx = tradingDays.indexWhere(toLocalDate(_) == from)
    if idx < 0 then from
    else tradingDays.lift(idx + delta).map(toLocalDate).getOrElse(from)

  extension [A](vec: Vector[A])
    private def indexOption(elem: A): Option[Int] =
      val i = vec.indexOf(elem)
      if i >= 0 then Some(i) else None
