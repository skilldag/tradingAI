package crquant.sdk

import crquant.data.expr.{ExprEval, FactorCatalog}
import crquant.data.provider.FieldStore
import java.time.Instant

/** rankExpr 白名单适配 — 禁止任意表达式 */
object ExprEvalSelection:

  def rankExpr(
      exprId: String,
      lookback: Int,
      store: FieldStore,
      symbols: Seq[Symbol],
      asOf: Instant,
      topK: Int,
  ): RankResult =
    FactorCatalog.expr(exprId, lookback) match
      case Left(_) => RankResult(Vector.empty)
      case Right(expr) =>
        val ranked = ExprEval.rankCross(expr, store, symbols, asOf)
        RankResult(ranked.take(topK.max(0)).map(_._1).toVector)
