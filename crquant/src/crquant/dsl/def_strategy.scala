package crquant.dsl

import crquant.backtest.Strategy
import scala.quoted.*

/** 编译期生成策略（Scala 3 宏） */
object def_strategy:

  inline def smaCross(
      inline name: String,
      inline fast: Int,
      inline slow: Int,
      inline size: Int = 100
  ): Strategy =
    ${ StrategyMacros.smaCrossImpl('name, 'fast, 'slow, 'size) }
