package crquant.sdk

import java.time.LocalDate

object MUserFeatures:

  def userFeatureExtractor(
      input: FeaturePanel,
      features: Seq[String],
  ): Either[String, FeaturePanel] =
    if features.isEmpty then Left("userFeatureExtractor: features must not be empty")
    else
      val specs = features.map(parseSpec).collectFirst { case Left(e) => e } match
        case Some(err) => return Left(err)
        case None      => features.map(parseSpec).collect { case Right(s) => s }
      var panel = input
      specs.foreach { spec =>
        panel = applySpec(panel, spec)
      }
      Right(panel)

  private enum UserSpec:
    case ZScore(col: String, out: String)
    case Demean(col: String, out: String)

  private def parseSpec(raw: String): Either[String, UserSpec] =
    val name = raw.trim.toLowerCase
    if name.startsWith("zscore_") then
      val col = name.drop(7)
      if col.isEmpty then Left(s"invalid user feature: $raw")
      else Right(UserSpec.ZScore(col, name))
    else if name.startsWith("demean_") then
      val col = name.drop(7)
      if col.isEmpty then Left(s"invalid user feature: $raw")
      else Right(UserSpec.Demean(col, name))
    else Left(s"unknown user feature: $raw (supported: zscore_*, demean_*)")

  private def applySpec(panel: FeaturePanel, spec: UserSpec): FeaturePanel =
    spec match
      case UserSpec.ZScore(col, out) => crossSection(panel, col, out, zscore = true)
      case UserSpec.Demean(col, out) => crossSection(panel, col, out, zscore = false)

  private def crossSection(
      panel: FeaturePanel,
      col: String,
      out: String,
      zscore: Boolean,
  ): FeaturePanel =
    val byDate = panel.rows.groupBy(_.date)
    val values = scala.collection.mutable.Map.empty[(LocalDate, Symbol), Double]
    byDate.foreach { case (date, rows) =>
      val nums = rows.flatMap(r => r.features.get(col).filter(v => !v.isNaN))
      if nums.nonEmpty then
        val mean = nums.sum / nums.size
        val std  = if zscore then math.sqrt(nums.map(v => (v - mean) * (v - mean)).sum / nums.size).max(1e-12) else 1.0
        rows.foreach { r =>
          val v = r.features.get(col).filter(!_.isNaN).map(x => if zscore then (x - mean) / std else x - mean)
          values((date, r.instrument)) = v.getOrElse(Double.NaN)
        }
    }
    val rows = panel.rows.map { r =>
      r.copy(features = r.features.updated(out, values.getOrElse((r.date, r.instrument), Double.NaN)))
    }
    FeaturePanel(rows, panel.groupedByInstrument)
