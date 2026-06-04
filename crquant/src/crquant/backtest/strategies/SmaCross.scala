package crquant.backtest.strategies

import crquant.backtest.{BacktestContext, Strategy}
import crquant.data.{Bar, TimeSeries}
import crquant.indicators.*

object SmaCross:
  def factory(size: Int = 100): (Int, Int) => Strategy =
    (fast, slow) => new SmaCross(fast, slow, size)

  def forData(size: Int = 100): TimeSeries => Strategy =
    _ => new SmaCross(5, 20, size)

class SmaCross(fastPeriod: Int = 5, slowPeriod: Int = 20, size: Int = 100)
    extends Strategy:

  private var fastMa: Vector[Double] = Vector.empty
  private var slowMa: Vector[Double] = Vector.empty

  override def init(context: BacktestContext): Unit =
    super.init(context)
    fastMa = context.closes.sma(fastPeriod)
    slowMa = context.closes.sma(slowPeriod)

  override def onBar(index: Int, bar: Bar): Unit =
    val f = fastMa(index)
    val s = slowMa(index)
    if f.isNaN || s.isNaN then return

    if f > s then
      if broker.position <= 0 then broker.buy(size)
    else if broker.position > 0 then
      broker.sell(broker.position)
