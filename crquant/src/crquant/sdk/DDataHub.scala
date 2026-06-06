package crquant.sdk

import crquant.data.DataHub
import crquant.data.provider.MemoryFieldStore
import crquant.data.qlib.QlibSymbols
import java.nio.file.Files
import java.time.{LocalDate, ZoneOffset}

private[sdk] object DDataHub:

  def bind(hub: DataHub): Unit = DataHub.bind(hub)

  def requireHub: Either[String, DataHub] =
    DataHub.bound.toRight("D bulk API: bind DataHub first (set QLIB_DATA_ROOT)")

  def tradingDays(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market,
  ): Either[String, Seq[LocalDate]] =
    if market != Market.CnStockA then Left(s"unsupported market: $market")
    else
      requireHub.map { hub =>
        if startDate.isAfter(endDate) then Seq.empty
        else hub.calendar.localDatesBetween(startDate, endDate)
      }

  def instrumentsBulk(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market,
  ): Either[String, Seq[Symbol]] =
    if market != Market.CnStockA then Left(s"unsupported market: $market")
    else
      requireHub.flatMap { hub =>
        val fromFs = scanFeatureDir(hub, startDate, endDate)
        if fromFs.nonEmpty then Right(fromFs)
        else
          hub.store match
            case m: MemoryFieldStore =>
              Right(m.symbols.filter(hasCloseInRange(hub, _, startDate, endDate)).sorted)
            case _ => Right(fromFs)
      }

  def historyData(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String],
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, HistoryPanel] =
    if frequency != Frequency.Daily then Left("historyData: only Daily supported in v1")
    else
      val norm = fields.map(_.trim.toLowerCase)
      norm.find(f => !HistoryFields.contains(f)) match
        case Some(bad) => Left(s"unknown field: $bad")
        case None =>
          requireHub.map { hub =>
            val rows = instruments.flatMap { sym =>
              if !hub.store.exists(sym) then Vector.empty
              else
                val loaded = norm.map(f => f -> hub.store.loadField(sym, f)).toMap
                hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
                  val inst = hub.calendar.toInstant(hub.calendar.toDayKey(ld))
                  val vals = norm.map { f =>
                    val s = loaded(f)
                    val i = s.times.indexOf(inst)
                    val v = if i < 0 then Double.NaN else s.values(i)
                    f -> v
                  }.toMap
                  Some(HistoryRow(ld, sym, vals))
                }
            }
            HistoryPanel(rows.toVector, groupedByInstrument)
          }

  def features(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String],
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, FeaturePanel] =
    if frequency != Frequency.Daily then Left("features: only Daily supported in v1")
    else
      val parsed = fields.map(DFeatureParser.parseLagField)
      parsed.collectFirst { case Left(e) => e } match
        case Some(err) => Left(err)
        case None =>
          val lags = parsed.collect { case Right(l) => l }
          requireHub.map { hub =>
            val rows = instruments.flatMap { sym =>
              if !hub.store.exists(sym) then Vector.empty
              else
                val fieldSeries = lags.map(_.field).distinct.map(f => f -> hub.store.loadField(sym, f)).toMap
                hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
                  val dayIdx = hub.calendar.indexOf(hub.calendar.toDayKey(ld))
                  if dayIdx < 0 then None
                  else
                    val feats = lags.map { lf =>
                      val lagIdx = hub.calendar.lagIndex(dayIdx, lf.lag)
                      val v =
                        if lagIdx < 0 then Double.NaN
                        else
                          val s = fieldSeries(lf.field)
                          if lagIdx >= s.length then Double.NaN else s.values(lagIdx)
                      s"${lf.field}_${lf.lag}" -> v
                    }.toMap
                    Some(FeatureRow(ld, sym, feats))
                }
            }
            FeaturePanel(rows.toVector, groupedByInstrument)
          }

  def factorValues(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      factorId: String,
      lookback: Int,
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, FeaturePanel] =
    requireHub.flatMap(h =>
      DFactorValues.compute(
        h,
        instruments,
        startDate,
        endDate,
        factorId,
        lookback,
        frequency,
        groupedByInstrument,
      ),
    )

  private val HistoryFields = Set("open", "high", "low", "close", "volume")

  private def scanFeatureDir(hub: DataHub, start: LocalDate, end: LocalDate): Seq[Symbol] =
    val featDir = hub.qlibRoot.resolve("features")
    if !Files.isDirectory(featDir) then Seq.empty
    else
      Files.list(featDir).toArray.toSeq.flatMap { p =>
        val name = p.asInstanceOf[java.nio.file.Path].getFileName.toString
        val sym  = QlibSymbols.fromQlibCode(name)
        if hub.store.exists(sym) && hasCloseInRange(hub, sym, start, end) then Some(sym)
        else None
      }.sorted.distinct

  private def hasCloseInRange(hub: DataHub, sym: String, start: LocalDate, end: LocalDate): Boolean =
    try
      val s   = hub.store.loadField(sym, "close")
      s.times.zip(s.values).exists { case (t, v) =>
        val d = t.atZone(ZoneOffset.UTC).toLocalDate
        !d.isBefore(start) && !d.isAfter(end) && !v.isNaN
      }
    catch case _: Exception => false
