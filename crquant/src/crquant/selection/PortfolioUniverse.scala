package crquant.selection

import crquant.data.{DataHub, TimeSeries}
import crquant.data.qlib.InstrumentIndex
import java.nio.file.Path
import java.time.{Instant, ZoneOffset}

/** 组合回测用：加载 feeds + 可选 PIT 成分过滤 */
object PortfolioUniverse:

  final case class Loaded(
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      label: String
  )

  def load(source: PoolSource, dataRoot: Path = DataHub.defaultDataRoot): Loaded =
    val hub = DataHub.load(dataRoot)
    source match
      case PoolSource.Watchlist(path) =>
        val uni = Universe.load(source, dataRoot, asOfLocal = None)
        Loaded(hub.loadMany(uni.symbols), None, PoolSource.label(source))
      case PoolSource.Instrument(index) =>
        val rows = InstrumentIndex.load(hub.qlibRoot, index)
        val syms = InstrumentIndex.allSymbols(rows).filter(hub.exists)
        require(syms.size >= 2, s"instrument $index needs >= 2 symbols with qlib data, got ${syms.size}")
        val onDay = (day: Instant) =>
          InstrumentIndex.membersAt(rows, day.atZone(ZoneOffset.UTC).toLocalDate).toSet
        Loaded(hub.loadMany(syms), Some(onDay), index)
