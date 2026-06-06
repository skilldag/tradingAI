package crquant.selection

import crquant.data.TimeSeries
import crquant.data.expr.{ExprEval, FactorCatalog}
import crquant.data.provider.FieldStore
import java.time.Instant

final case class MomentumFactor(lookbackDays: Int = 20, factorId: String = "momentum") extends Factor:

  def name: String = s"${factorId.trim.toLowerCase}$lookbackDays"

  def score(series: TimeSeries, asOf: Instant): Option[Double] =
    FactorCatalog.expr(factorId, lookbackDays).toOption.flatMap { expr =>
      val times  = series.bars.map(_.time)
      val closes = series.bars.map(_.close)
      ExprEval.valueAt(ExprEval.evalFromCloses(series.symbol, times, closes, expr), asOf)
    }

  /** 与 FactorCatalog / ExprEval 路径对齐 — 供测试与 bulk 对照 */
  def scoreFromStore(store: FieldStore, symbol: String, asOf: Instant): Option[Double] =
    FactorCatalog.expr(factorId, lookbackDays) match
      case Left(_) => None
      case Right(expr) =>
        ExprEval.valueAt(ExprEval.evalSeries(expr, store, symbol), asOf)
