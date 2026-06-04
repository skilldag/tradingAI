package crquant.dsl

import crquant.backtest.Strategy
import crquant.backtest.strategies.SmaCross
import scala.quoted.*

private object StrategyMacros:

  /** 编译期校验参数后展开为 `SmaCross`（与手写策略行为一致） */
  def smaCrossImpl(
      name: Expr[String],
      fast: Expr[Int],
      slow: Expr[Int],
      size: Expr[Int]
  )(using Quotes): Expr[Strategy] =
    val (f, s, z) = validateParams(fast, slow, size)
    val _         = name
    '{ new SmaCross(${ Expr(f) }, ${ Expr(s) }, ${ Expr(z) }) }

  private def validateParams(fast: Expr[Int], slow: Expr[Int], size: Expr[Int])(using
      Quotes
  ): (Int, Int, Int) =
    import quotes.reflect.*
    val f = constInt(fast, "fast")
    val s = constInt(slow, "slow")
    val z = constInt(size, "size")
    if f >= s then report.errorAndAbort(s"def_strategy: fast ($f) must be < slow ($s)")
    if f < 1 || s < 1 || z < 1 then
      report.errorAndAbort("def_strategy: periods and size must be >= 1")
    (f, s, z)

  private def constInt(e: Expr[Int], label: String)(using Quotes): Int =
    import quotes.reflect.*
    e.value.getOrElse(
      report.errorAndAbort(s"def_strategy: $label must be a compile-time constant")
    )
