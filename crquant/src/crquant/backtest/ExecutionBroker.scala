package crquant.backtest

import crquant.data.{Bar, Tick}

/** 回测/纸面撮合共用接口 */
trait ExecutionBroker:
  def cash: Double
  def position: Int
  def trades: Vector[Trade]
  def buy(size: Int): Unit
  def sell(size: Int): Unit
  def fillAtOpen(bar: Bar): Unit
  def fillAtTick(tick: Tick): Unit
  def equityAtClose(bar: Bar): Double
  def equityAtTick(tick: Tick): Double
