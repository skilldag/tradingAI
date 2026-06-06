package crquant.sdk

import java.time.LocalDate

object MShift:

  def shiftColumn(
      panel: FeaturePanel,
      column: String,
      periods: Int,
      outputColumn: Option[String] = None,
  ): Either[String, FeaturePanel] =
    if periods < 0 then Left(s"shift: periods must be >= 0, got $periods")
    else
      val col = column.trim.toLowerCase
      val out = outputColumn.map(_.trim.toLowerCase).getOrElse(s"shift($col,$periods)")
      val lagged = lagByInstrument(panel, col, periods)
      val rows = panel.rows.map { r =>
        val v = lagged.getOrElse((r.date, r.instrument), Double.NaN)
        r.copy(features = r.features.updated(out, v))
      }
      Right(FeaturePanel(rows, panel.groupedByInstrument))

  private type RowKey = (LocalDate, Symbol)

  private def lagByInstrument(panel: FeaturePanel, col: String, periods: Int): Map[RowKey, Double] =
    panel.byInstrument.flatMap { case (_, rows) =>
      val sorted = rows.sortBy(_.date)
      sorted.zipWithIndex.flatMap { case (row, idx) =>
        val v =
          if idx >= periods then sorted(idx - periods).features.get(col)
          else None
        Some((row.date, row.instrument) -> v.getOrElse(Double.NaN))
      }
    }
