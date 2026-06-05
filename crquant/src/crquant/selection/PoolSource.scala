package crquant.selection

import java.nio.file.Path

/** 选股/回测 universe 来源 */
enum PoolSource:
  case Watchlist(path: Path)
  case Instrument(index: String)

object PoolSource:

  def fromString(raw: String, watchlistPath: Path): PoolSource =
    val p = raw.trim.toLowerCase
    if p.isEmpty || p == "watchlist" then Watchlist(watchlistPath)
    else Instrument(p)

  def label(source: PoolSource): String =
    source match
      case Watchlist(_)    => "watchlist"
      case Instrument(idx) => idx
