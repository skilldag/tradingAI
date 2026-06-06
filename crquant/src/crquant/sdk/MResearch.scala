package crquant.sdk

import java.time.LocalDate

/** M 研究 bulk — filter / rankCrossSection / generalFeatureExtractor */
object MResearch:

  def generalFeatureExtractor(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      features: Seq[String],
      lookback: Int = 20,
  ): Either[String, ModuleData[FeaturePanel]] =
    if features.isEmpty then Left("generalFeatureExtractor: features must not be empty")
    else
      val parsed = features.map(MFeatureParser.parse)
      parsed.collectFirst { case Left(e) => e } match
        case Some(err) => Left(err)
        case None =>
          buildPanel(instruments, startDate, endDate, parsed.collect { case Right(r) => r }, lookback)
            .map(ModuleData.apply)

  def filter(panel: FeaturePanel, expr: String): Either[String, ModuleData[FeaturePanel]] =
    MFilter.filterFeature(panel, expr).map(ModuleData.apply)

  def filter(panel: HistoryPanel, expr: String): Either[String, ModuleData[HistoryPanel]] =
    MFilter.filterHistory(panel, expr).map(ModuleData.apply)

  def rankCrossSection(
      panel: FeaturePanel,
      date: LocalDate,
      featureCol: String,
      topK: Int,
  ): RankResult =
    val col = featureCol.trim.toLowerCase
    val scored = panel.rows
      .filter(_.date == date)
      .flatMap { r =>
        r.features.get(col).filter(v => !v.isNaN).map(v => r.instrument -> v)
      }
      .sortBy(-_._2)
      .take(topK.max(0))
      .map(_._1)
      .toVector
    RankResult(scored)

  def derivedFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    if features.isEmpty then Left("derivedFeatureExtractor: features must not be empty")
    else MDerivedEval.applyDerived(inputData, features).map(ModuleData.apply)

  def joinFeature(
      left: FeaturePanel,
      right: FeaturePanel,
      on: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    MJoin.joinFeature(left, right, on).map(ModuleData.apply)

  def joinHistory(
      left: HistoryPanel,
      right: HistoryPanel,
      on: Seq[String],
  ): Either[String, ModuleData[HistoryPanel]] =
    MJoin.joinHistory(left, right, on).map(ModuleData.apply)

  def transform(
      data: FeaturePanel,
      config: TransformConfig,
  ): Either[String, ModuleData[FeaturePanel]] =
    MTransform.transform(data, config).map(ModuleData.apply)

  def shift(
      panel: FeaturePanel,
      column: String,
      periods: Int,
      outputColumn: Option[String] = None,
  ): Either[String, ModuleData[FeaturePanel]] =
    MShift.shiftColumn(panel, column, periods, outputColumn).map(ModuleData.apply)

  def userFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    MUserFeatures.userFeatureExtractor(inputData, features).map(ModuleData.apply)

  def cachedGeneralFeatureExtractor(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      features: Seq[String],
      lookback: Int = 20,
  ): Either[String, ModuleData[FeaturePanel]] =
    Mcached.apply(
      "generalFeatureExtractor",
      Map(
        "instruments" -> instruments.sorted.mkString(","),
        "start"       -> startDate.toString,
        "end"         -> endDate.toString,
        "features"    -> features.sorted.mkString(","),
        "lookback"    -> lookback.toString,
      ),
    )(generalFeatureExtractor(instruments, startDate, endDate, features, lookback))

  def cachedDerivedFeatureExtractor(
      inputData: FeaturePanel,
      features: Seq[String],
  ): Either[String, ModuleData[FeaturePanel]] =
    Mcached.apply(
      "derivedFeatureExtractor",
      Map(
        "panel"    -> panelFingerprint(inputData),
        "features" -> features.sorted.mkString(","),
      ),
    )(derivedFeatureExtractor(inputData, features))

  private def panelFingerprint(panel: FeaturePanel): String =
    if panel.rows.isEmpty then "empty"
    else
      val h = panel.rows.head
      val t = panel.rows.last
      s"${panel.rows.size}:${h.date}:${h.instrument}:${t.date}:${t.instrument}"

  private type RowKey = (LocalDate, Symbol)

  private def buildPanel(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      reqs: Seq[MFeatureParser.FeatureReq],
      lookback: Int,
  ): Either[String, FeaturePanel] =
    val lagNames  = scala.collection.mutable.LinkedHashSet.empty[String]
    val factorIds = scala.collection.mutable.LinkedHashSet.empty[String]
    val ratios    = scala.collection.mutable.ArrayBuffer.empty[MFeatureParser.FeatureReq.Ratio]
    reqs.foreach {
      case MFeatureParser.FeatureReq.Lag(n)        => lagNames += n
      case MFeatureParser.FeatureReq.Factor(id)    => factorIds += id
      case r: MFeatureParser.FeatureReq.Ratio =>
        ratios += r
        lagNames += s"${r.num.field}_${r.num.lag}"
        lagNames += s"${r.den.field}_${r.den.lag}"
    }
    var table = Map.empty[RowKey, Map[String, Double]]
    if lagNames.nonEmpty then
      D.features(instruments, startDate, endDate, lagNames.toSeq) match
        case Left(e) => return Left(e)
        case Right(p) =>
          table = p.rows.map(r => (r.date, r.instrument) -> r.features).toMap
    for fid <- factorIds do
      D.factorValues(instruments, startDate, endDate, fid, lookback) match
        case Left(e) => return Left(e)
        case Right(p) =>
          p.rows.foreach { row =>
            val k = (row.date, row.instrument)
            table = table.updated(k, table.getOrElse(k, Map.empty) ++ row.features)
          }
    ratios.foreach { ratio =>
      val numKey = s"${ratio.num.field}_${ratio.num.lag}"
      val denKey = s"${ratio.den.field}_${ratio.den.lag}"
      table = table.map { case (k, feats) =>
        val v =
          for
            a <- feats.get(numKey)
            b <- feats.get(denKey)
            if !a.isNaN && !b.isNaN && b != 0.0
          yield a / b
        k -> (feats ++ v.map(ratio.name -> _).toMap)
      }
    }
    val rows = table.toVector
      .sortBy { case ((d, s), _) => (d.toEpochDay, s) }
      .map { case ((d, s), feats) => FeatureRow(d, s, feats) }
    Right(FeaturePanel(rows, groupedByInstrument = true))
