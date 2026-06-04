package crquant.backtest

import crquant.data.Bar

abstract class Strategy:
  protected var ctx: BacktestContext = null

  protected def broker: ExecutionBroker = ctx.broker

  def init(context: BacktestContext): Unit =
    ctx = context

  def onBar(index: Int, bar: Bar): Unit

  def onTick(index: Int, bar: Bar): Unit   = ()
  def onOrder(index: Int, bar: Bar): Unit  = ()
  def onTrade(index: Int, bar: Bar): Unit  = ()
