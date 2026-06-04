package crquant.dsl

import crquant.backtest.{BacktestContext, Strategy}
import crquant.backtest.strategies.SmaCross
import crquant.data.Bar
import crquant.indicators.*

/** 声明式策略构建器：`on(Event.Bar) { ... }` */
object StrategyDsl:

  final class Builder:
    private var fastPeriod  = 5
    private var slowPeriod  = 20
    private var tradeSize   = 100
    private var barHandler: Option[(BacktestContext, Int, Bar) => Unit]   = None
    private var tickHandler: Option[(BacktestContext, Int, Bar) => Unit] = None

    def intParam(name: String, value: Int): Unit = name.toLowerCase match
      case "fast" => fastPeriod = value
      case "slow" => slowPeriod = value
      case "size" => tradeSize = value
      case other  => throw IllegalArgumentException(s"unknown param: $other")

    def on(event: Event)(block: (BacktestContext, Int, Bar) => Unit): Unit =
      event match
        case Event.Bar   => barHandler = Some(block)
        case Event.Tick  => tickHandler = Some(block)
        case Event.Order => ()
        case Event.Trade => ()

    def result: Strategy =
      barHandler match
        case Some(handler) =>
          new ScriptedStrategy(fastPeriod, slowPeriod, tradeSize, handler, tickHandler)
        case None =>
          SmaCross(fastPeriod, slowPeriod, tradeSize)

  def build(f: Builder => Unit): Strategy =
    val b = Builder()
    f(b)
    b.result

  private final class ScriptedStrategy(
      fastPeriod: Int,
      slowPeriod: Int,
      tradeSize: Int,
      barHandler: (BacktestContext, Int, Bar) => Unit,
      tickHandler: Option[(BacktestContext, Int, Bar) => Unit]
  ) extends Strategy:
    private var fastMa = Vector.empty[Double]
    private var slowMa = Vector.empty[Double]

    override def init(context: BacktestContext): Unit =
      super.init(context)
      fastMa = context.closes.sma(fastPeriod)
      slowMa = context.closes.sma(slowPeriod)

    override def onBar(index: Int, bar: Bar): Unit =
      barHandler(ctx, index, bar)

    override def onTick(index: Int, bar: Bar): Unit =
      tickHandler.foreach(_(ctx, index, bar))
