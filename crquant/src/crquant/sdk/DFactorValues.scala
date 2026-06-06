package crquant.sdk

import crquant.data.DataHub
import crquant.data.expr.{ExprEval, FactorCatalog}
import java.time.LocalDate

private[sdk] object DFactorValues:

  def compute(
      hub: DataHub,
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      factorId: String,
      lookback: Int,
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, FeaturePanel] =
    if frequency != Frequency.Daily then Left("factorValues: only Daily supported in v1")
    else
      FactorCatalog.expr(factorId, lookback).map { expr =>
        val col  = FactorCatalog.columnName(factorId, lookback)
        val rows = instruments.flatMap { sym =>
          if !hub.store.exists(sym) then Vector.empty
          else
            val series = ExprEval.evalSeries(expr, hub.store, sym)
            hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
              val inst = hub.calendar.toInstant(hub.calendar.toDayKey(ld))
              val v    = ExprEval.valueAt(series, inst).getOrElse(Double.NaN)
              Some(FeatureRow(ld, sym, Map(col -> v)))
            }
        }
        FeaturePanel(rows.toVector, groupedByInstrument)
      }
