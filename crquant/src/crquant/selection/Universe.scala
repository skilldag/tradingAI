package crquant.selection

import crquant.data.{AdjustKind, DataCatalog}
import java.nio.file.{Files, Path}

final case class UniverseResult(symbols: Seq[String], skipped: Seq[String])

object Universe:

  def load(path: Path, dataRoot: Path = DataCatalog.defaultDataRoot): UniverseResult =
    if !Files.exists(path) then throw new java.io.FileNotFoundException(path.toString)
    val raw = Files.readString(path).linesIterator
      .map(_.trim)
      .filter(_.nonEmpty)
      .filterNot(_.startsWith("#"))
      .toSeq
    require(raw.size >= 2, s"watchlist needs >= 2 symbols: $path")
    val cat = DataCatalog.load(dataRoot)
    val (ok, bad) = raw.partition(sym => Files.exists(cat.resolvePath(sym, AdjustKind.Qfq)))
    UniverseResult(ok, bad)
