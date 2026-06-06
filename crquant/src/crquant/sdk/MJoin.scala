package crquant.sdk

import java.time.LocalDate

object MJoin:

  def joinFeature(
      left: FeaturePanel,
      right: FeaturePanel,
      on: Seq[String],
  ): Either[String, FeaturePanel] =
    joinKeys(on).flatMap { keyFn =>
      val rightByKey = right.rows.map(r => keyFn(r.date, r.instrument) -> r).toMap
      val merged = left.rows.flatMap { l =>
        rightByKey.get(keyFn(l.date, l.instrument)) match
          case None => None
          case Some(r) =>
            val overlap = l.features.keySet.intersect(r.features.keySet)
            if overlap.nonEmpty then return Left(s"column conflict: ${overlap.mkString(", ")}")
            Some(FeatureRow(l.date, l.instrument, l.features ++ r.features))
      }
      Right(FeaturePanel(merged.toVector, left.groupedByInstrument))
    }

  def joinHistory(
      left: HistoryPanel,
      right: HistoryPanel,
      on: Seq[String],
  ): Either[String, HistoryPanel] =
    joinKeys(on).flatMap { keyFn =>
      val rightByKey = right.rows.map(r => keyFn(r.date, r.instrument) -> r).toMap
      val merged = left.rows.flatMap { l =>
        rightByKey.get(keyFn(l.date, l.instrument)) match
          case None => None
          case Some(r) =>
            val overlap = l.values.keySet.intersect(r.values.keySet)
            if overlap.nonEmpty then return Left(s"column conflict: ${overlap.mkString(", ")}")
            Some(HistoryRow(l.date, l.instrument, l.values ++ r.values))
      }
      Right(HistoryPanel(merged.toVector, left.groupedByInstrument))
    }

  private def joinKeys(on: Seq[String]): Either[String, (LocalDate, Symbol) => (LocalDate, Symbol)] =
    val norm = on.map(_.trim.toLowerCase).sorted
    if norm == Seq("date", "instrument") then
      Right((d, s) => (d, s))
    else if norm == Seq("date") then Left("join on date only not supported in v1")
    else if norm == Seq("instrument") then Left("join on instrument only not supported in v1")
    else Left(s"unsupported join keys: ${on.mkString(", ")}")
