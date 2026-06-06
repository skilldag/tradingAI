package crquant.sdk

import io.circe.Json
import io.circe.syntax.*
import java.time.LocalDate

/** FeaturePanel / HistoryPanel → Highcharts options JSON */
object PlotConverter:

  private val Ohlc = Seq("open", "high", "low", "close")

  def toHighcharts(df: PlotInput, params: PlotParams): Either[String, Json] =
    df match
      case PlotInput.RawHighcharts(json) =>
        Right(params.options.fold(json)(o => deepMerge(json, o)))
      case PlotInput.SeriesMap(cols) =>
        seriesMapToHighcharts(cols, params)
      case PlotInput.PanelFp(panel) =>
        featurePanelToHighcharts(panel, params)
      case PlotInput.PanelHp(panel) =>
        historyPanelToHighcharts(panel, params)

  private def featurePanelToHighcharts(
      panel: FeaturePanel,
      params: PlotParams,
  ): Either[String, Json] =
    val rows = filterRows(panel.rows, params.instrument, _.instrument)
    if params.candlestick then candlestickFromRows(rows, params, _.features, _.date)
    else lineFromRows(rows, params, rowValues = _.features, getDate = _.date)

  private def historyPanelToHighcharts(
      panel: HistoryPanel,
      params: PlotParams,
  ): Either[String, Json] =
    val rows = filterRows(panel.rows, params.instrument, _.instrument)
    if params.candlestick then candlestickFromRows(rows, params, _.values, _.date)
    else lineFromRows(rows, params, rowValues = _.values, getDate = _.date)

  private def filterRows[A](
      rows: Vector[A],
      instrument: Option[String],
      getInst: A => Symbol,
  ): Either[String, Vector[A]] =
    if rows.isEmpty then Left("plot: empty panel")
    else
      val insts = rows.map(getInst).distinct
      val filtered = instrument match
        case Some(sym) => rows.filter(r => getInst(r) == sym)
        case None if insts.size == 1 => rows.filter(r => getInst(r) == insts.head)
        case None => return Left("plot: multi-instrument panel, set instrument=...")
      if filtered.isEmpty then Left("plot: no rows for instrument")
      else Right(filtered)

  private def lineFromRows[A](
      rowsE: Either[String, Vector[A]],
      params: PlotParams,
      rowValues: A => Map[String, Double],
      getDate: A => LocalDate,
  ): Either[String, Json] =
    rowsE.flatMap { rows =>
      val sorted  = rows.sortBy(getDate)
      val allCols = sorted.flatMap(r => rowValues(r).keys).distinct.sorted
      val yCols   = params.y.getOrElse(allCols)
      if yCols.isEmpty then Left("plot: no y columns")
      else
        val paneGroups = params.panes.getOrElse(Seq(yCols))
        val unknown    = paneGroups.flatten.filter(c => !allCols.contains(c)).distinct
        if unknown.nonEmpty then Left(s"plot: unknown columns: ${unknown.mkString(", ")}")
        else
          val useStock  = params.stock.getOrElse(true)
          val chartType = params.chartType.getOrElse("line")
          val titleText = params.title.getOrElse("plot")
          val series = paneGroups.zipWithIndex.flatMap { (cols, paneIdx) =>
            cols.map { col =>
              val data = sorted.map { r =>
                val v = round(rowValues(r).getOrElse(col, Double.NaN), params.doublePrecision)
                if useStock then Json.arr(dateToMs(getDate(r)).asJson, v.asJson)
                else v.asJson
              }
              Json.obj(
                "name"  -> col.asJson,
                "type"  -> chartType.asJson,
                "data"  -> data.asJson,
                "yAxis" -> paneIdx.asJson,
              )
            }
          }
          val yAxes = paneGroups.indices.map { i =>
            Json.obj("title" -> Json.obj("text" -> paneGroups(i).mkString(", ").asJson))
          }
          val xAxis =
            if useStock then Json.obj("type" -> "datetime".asJson)
            else Json.obj("categories" -> sorted.map(r => formatDate(getDate(r))).asJson)
          val base = Json.obj(
            "chart"  -> Json.obj("type" -> chartType.asJson),
            "title"  -> Json.obj("text" -> titleText.asJson),
            "xAxis"  -> xAxis,
            "yAxis"  -> (if yAxes.size > 1 then yAxes.asJson else Json.arr(yAxes.headOption.getOrElse(Json.obj())).asJson),
            "series" -> series.asJson,
            "stock"  -> useStock.asJson,
          )
          Right(params.options.fold(base)(o => deepMerge(base, o)))
    }

  private def candlestickFromRows[A](
      rowsE: Either[String, Vector[A]],
      params: PlotParams,
      rowValues: A => Map[String, Double],
      getDate: A => LocalDate,
  ): Either[String, Json] =
    rowsE.flatMap { rows =>
      val sorted    = rows.sortBy(getDate)
      val lowerKeys = sorted.headOption.map(r => rowValues(r).keys.map(_.toLowerCase).toSet).getOrElse(Set.empty)
      val missing   = Ohlc.filterNot(lowerKeys.contains)
      if missing.nonEmpty then Left(s"plot: candlestick requires columns: ${Ohlc.mkString(", ")}")
      else
        val colMap = Ohlc.map { k =>
          k -> sorted.headOption.flatMap(r => rowValues(r).keys.find(_.equalsIgnoreCase(k))).getOrElse(k)
        }.toMap
        val useStock  = params.stock.getOrElse(true)
        val titleText = params.title.getOrElse("candlestick")
        val data = sorted.map { r =>
          val vals = rowValues(r)
          val o    = round(vals.getOrElse(colMap("open"), Double.NaN), params.doublePrecision)
          val h    = round(vals.getOrElse(colMap("high"), Double.NaN), params.doublePrecision)
          val l    = round(vals.getOrElse(colMap("low"), Double.NaN), params.doublePrecision)
          val c    = round(vals.getOrElse(colMap("close"), Double.NaN), params.doublePrecision)
          if useStock then Json.arr(dateToMs(getDate(r)).asJson, o.asJson, h.asJson, l.asJson, c.asJson)
          else Json.arr(o.asJson, h.asJson, l.asJson, c.asJson)
        }
        val base = Json.obj(
          "chart"  -> Json.obj("type" -> "stock".asJson),
          "title"  -> Json.obj("text" -> titleText.asJson),
          "xAxis"  -> Json.obj("type" -> (if useStock then "datetime".asJson else "category".asJson)),
          "series" -> Json.arr(
            Json.obj(
              "type" -> "candlestick".asJson,
              "name" -> params.instrument.getOrElse("OHLC").asJson,
              "data" -> data.asJson,
            ),
          ),
          "stock" -> useStock.asJson,
        )
        Right(params.options.fold(base)(o => deepMerge(base, o)))
    }

  private def seriesMapToHighcharts(
      cols: Map[String, Seq[Double]],
      params: PlotParams,
  ): Either[String, Json] =
    if cols.isEmpty then Left("plot: empty series map")
    else
      val lens = cols.values.map(_.length).toSet
      if lens.size != 1 then Left("plot: series length mismatch")
      else
        val yCols   = params.y.getOrElse(cols.keys.toSeq.sorted)
        val unknown = yCols.filterNot(cols.contains)
        if unknown.nonEmpty then Left(s"plot: unknown columns: ${unknown.mkString(", ")}")
        else
          val chartType = params.chartType.getOrElse("line")
          val titleText = params.title.getOrElse("plot")
          val n         = lens.head
          val categories = (0 until n).map(_.toString)
          val series = yCols.map { col =>
            val data = cols(col).map(v => round(v, params.doublePrecision).asJson)
            Json.obj("name" -> col.asJson, "type" -> chartType.asJson, "data" -> data.asJson)
          }
          val base = Json.obj(
            "chart"  -> Json.obj("type" -> chartType.asJson),
            "title"  -> Json.obj("text" -> titleText.asJson),
            "xAxis"  -> Json.obj("categories" -> categories.asJson),
            "series" -> series.asJson,
            "stock"  -> false.asJson,
          )
          Right(params.options.fold(base)(o => deepMerge(base, o)))

  private def round(v: Double, precision: Int): Double =
    if v.isNaN || v.isInfinity then v
    else BigDecimal(v).setScale(precision, BigDecimal.RoundingMode.HALF_UP).toDouble

  private def formatDate(d: LocalDate): String =
    f"${d.getYear}%04d${d.getMonthValue}%02d${d.getDayOfMonth}%02d"

  private def dateToMs(d: LocalDate): Long =
    d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant.toEpochMilli

  private def deepMerge(base: Json, overlay: Json): Json =
    (base, overlay) match
      case (Json.Null, o) => o
      case (b, Json.Null) => b
      case (b, o) if b.isObject && o.isObject =>
        val merged = b.asObject.get.toList ++ o.asObject.get.toList
        val combined = merged.groupMapReduce(_._1)(_._2)(deepMerge)
        Json.fromJsonObject(io.circe.JsonObject.fromIterable(combined.toList))
      case (_, o) => o
