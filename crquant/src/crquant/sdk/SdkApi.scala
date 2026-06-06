package crquant.sdk

import java.time.{Instant, LocalDate}
import scala.collection.mutable

trait StrategyLifecycle:
  def prepare(ctx: StrategyContext): Unit = ()
  def initialize(ctx: StrategyContext): Unit = ()
  def beforeTrading(ctx: StrategyContext, data: BarData): Unit = ()
  def handleBar(ctx: StrategyContext, data: BarData): Unit
  def afterTrading(ctx: StrategyContext, data: BarData): Unit = ()
  def handleOrder(ctx: StrategyContext, order: SdkOrder): Unit = ()
  def handleTrade(ctx: StrategyContext, trade: SdkTrade): Unit = ()
  def handleTick(ctx: StrategyContext, tick: SdkTick): Unit = ()

trait CalendarApi:
  def tradingDay: LocalDate
  def tradingDayIndex: Int
  def isRebalanceDay: Boolean
  def prevTradingDay(from: LocalDate = tradingDay): LocalDate
  def nextTradingDay(from: LocalDate = tradingDay): LocalDate

trait BarData:
  def current(symbol: Symbol, field: BarField): Option[Double]
  def history(
      symbol: Symbol,
      field: BarField,
      count: Int,
      freq: Frequency = Frequency.Daily,
  ): Vector[Double]
  def currentTime: Instant

trait AccountApi:
  def cash: Double
  def totalValue: Double
  def positions: Map[Symbol, Position]
  def position(symbol: Symbol): Option[Position]

trait TradeApi:
  def rebalanceEqualWeight(symbols: Seq[Symbol]): Unit
  def rebalanceToWeights(weights: Map[Symbol, Double]): Unit
  def order(symbol: Symbol, qty: Int, limitPrice: Option[Double] = None): OrderId
  def orderTarget(symbol: Symbol, targetQty: Int): OrderId
  def orderTargetPercent(symbol: Symbol, pct: Double): OrderId
  def orderTargetValue(symbol: Symbol, value: Double): OrderId
  def orderValue(symbol: Symbol, value: Double): OrderId
  def orderPercent(symbol: Symbol, pct: Double): OrderId
  def orderLots(symbol: Symbol, lots: Int): OrderId
  def cancelOrder(orderId: OrderId): Boolean

trait OrderQueryApi:
  def openOrders: Seq[SdkOrder]
  def orders: Seq[SdkOrder]
  def trades: Seq[SdkTrade]
  def order(id: OrderId): Option[SdkOrder]

trait WeightTableApi:
  def weightsOn(day: LocalDate): Option[Map[Symbol, Double]]

trait SelectionApi:
  def rank(factorId: FactorId, lookback: Int): RankResult
  def rankExpr(exprId: String, lookback: Int): RankResult

abstract class StrategyContext:
  def params: StrategyParams
  def config: RunConfig
  def options: mutable.Map[String, Any]
  def userStore: mutable.Map[String, Any]
  def runMode: RunMode
  def startDate: LocalDate
  def endDate: LocalDate
  def log(msg: String): Unit
  def setInstruments(symbols: Seq[Symbol]): Unit = ()

/** 引擎运行时能力 — 脚本经 D/M Facade 访问 */
private[sdk] trait StrategyRuntime:
  def instruments: Seq[Symbol]
  def calendar: CalendarApi
  def account: AccountApi
  def trade: TradeApi
  def orders: OrderQueryApi
  def selection: SelectionApi
  def weights: WeightTableApi
  def loadWeights(relativePath: String): Either[String, Unit]
