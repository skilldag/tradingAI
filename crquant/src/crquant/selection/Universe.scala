package crquant.selection

import crquant.data.DataHub
import crquant.data.qlib.InstrumentIndex
import java.nio.file.{Files, Path}
import java.time.LocalDate

final case class UniverseResult(symbols: Seq[String], skipped: Seq[String])

object Universe:

  def load(path: Path, dataRoot: Path = DataHub.defaultDataRoot): UniverseResult =
    load(PoolSource.Watchlist(path), dataRoot, asOfLocal = None)

  def load(source: PoolSource, dataRoot: Path, asOfLocal: Option[LocalDate]): UniverseResult =
    val hub = DataHub.load(dataRoot)
    source match
      case PoolSource.Watchlist(path) =>
        if !Files.exists(path) then throw new java.io.FileNotFoundException(path.toString)
        val raw = Files.readString(path).linesIterator
          .map(_.trim)
          .filter(_.nonEmpty)
          .filterNot(_.startsWith("#"))
          .toSeq
        require(raw.size >= 2, s"watchlist needs >= 2 symbols: $path")
        partitionExists(hub, raw)
      case PoolSource.Instrument(index) =>
        val asOf = asOfLocal.getOrElse(defaultAsOf(hub))
        val rows = InstrumentIndex.load(hub.qlibRoot, index)
        val raw  = InstrumentIndex.membersAt(rows, asOf)
        require(raw.nonEmpty, s"no instrument members for $index at $asOf")
        partitionExists(hub, raw)

  private def partitionExists(hub: DataHub, raw: Seq[String]): UniverseResult =
    val (ok, bad) = raw.partition(hub.exists)
    UniverseResult(ok, bad)

  private def defaultAsOf(hub: DataHub): LocalDate =
    val cal = hub.calendar
    require(cal.size > 0, "qlib calendar is empty")
    val day = cal.dayAt(cal.size - 1)
    LocalDate.parse(day)
