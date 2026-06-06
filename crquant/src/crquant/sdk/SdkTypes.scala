package crquant.sdk

import crquant.data.AShareCostConfig
import java.time.Instant

enum RunMode:
  case Backtest, Live

enum BarField:
  case Open, High, Low, Close, Volume

enum Frequency:
  case Daily, Minute

enum FactorId(val key: String):
  case Momentum extends FactorId("momentum")
  case Return extends FactorId("return")

final case class StrategyParams(
    var pool: String = "watchlist",
    var topK: Int = 10,
    var lookback: Int = 20,
    var rebalance: String = "monthly_first",
)

final case class RunConfig(
    var initialCash: Double = 100_000.0,
    var commission: AShareCostConfig = AShareCostConfig.Default,
    var slippageBps: Int = AShareCostConfig.Default.slippageBps,
    /** 有 minute 数据时：handleTick 内 order/orderValue 按 tick 价即时成交 */
    var tickImmediate: Boolean = false,
    /** BigQuant volume_limit；0 表示不限制 */
    var volumeLimit: Double = 0.025,
    var orderPriceFieldBuy: BarField = BarField.Open,
    var orderPriceFieldSell: BarField = BarField.Close,
    var autoCancelNonTradable: Boolean = true,
):
  def effectiveCost: AShareCostConfig = commission.copy(slippageBps = slippageBps)

object Commission:
  val aShareDefault: AShareCostConfig = AShareCostConfig.Default

type Symbol = String

final case class SdkTick(
    symbol: Symbol,
    time: Instant,
    price: Double,
    size: Double,
)

final case class Position(
    symbol: Symbol,
    qty: Int,
    avgCost: Double,
    marketValue: Double,
)

final class RankResult private (private val symbols: Vector[Symbol]):
  def top(k: Int): Seq[Symbol] = symbols.take(k.max(0))

object RankResult:
  def apply(symbols: Vector[Symbol]): RankResult = new RankResult(symbols)

enum Market:
  case CnStockA

final case class HistoryRow(
    date: java.time.LocalDate,
    instrument: Symbol,
    values: Map[String, Double],
)

final case class HistoryPanel(
    rows: Vector[HistoryRow],
    groupedByInstrument: Boolean,
):
  def byInstrument: Map[Symbol, Vector[HistoryRow]] =
    rows.groupBy(_.instrument).withDefaultValue(Vector.empty)

final case class FeatureRow(
    date: java.time.LocalDate,
    instrument: Symbol,
    features: Map[String, Double],
)

final case class FeaturePanel(
    rows: Vector[FeatureRow],
    groupedByInstrument: Boolean,
):
  def byInstrument: Map[Symbol, Vector[FeatureRow]] =
    rows.groupBy(_.instrument).withDefaultValue(Vector.empty)

/** BigQuant 模块 .data 返回包装 */
final case class ModuleData[A](data: A)
