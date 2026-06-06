package crquant.sdk

import crquant.data.{DataLoader, TimeSeries}
import java.nio.file.{Files, Path}

/** 可选分钟 K 线 — `data/minute/{symbol}.csv` */
object MinuteBarStore:

  def loadOptional(dataRoot: Path, symbols: Iterable[String]): Map[String, TimeSeries] =
    val dir = dataRoot.resolve("minute")
    if !Files.isDirectory(dir) then Map.empty
    else
      symbols.flatMap { sym =>
        val path = dir.resolve(s"$sym.csv")
        if Files.exists(path) then
          try Some(sym -> DataLoader.loadCsv(sym, path))
          catch case _: Exception => None
        else None
      }.toMap
