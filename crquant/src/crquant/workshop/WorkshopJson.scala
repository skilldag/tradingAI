package crquant.workshop

import crquant.actions.QuantActions
import crquant.data.DataHub
import java.nio.file.Path

/** 解析 workshop API / tool 入参 */
object WorkshopJson:

  def poolFromRoot(root: Path): PoolSnapshot =
    val data = root.resolve("data")
    val hub  = DataHub.tryLoad(data)
    val syms = QuantActions.readWatchlist(root).map { sym =>
      PoolSymbol(sym, hub.exists(_.exists(sym)))
    }
    PoolSnapshot(syms.toList)

  def parseSpec(json: String): Either[String, StrategySpec] =
    val name   = strField(json, "name").getOrElse("")
    val sel    = parseSelection(json)
    val tim    = parseTiming(json)
    if sel.isEmpty && tim.isEmpty then Left("spec 至少需 selection 或 timing 之一")
    else Right(StrategySpec(name, sel, tim, strField(json, "source").getOrElse("workshop")))

  private def parseSelection(json: String): Option[SelectionSpec] =
    val block = objectField(json, "selection")
    block.flatMap { b =>
      val fid = strField(b, "factorId")
      fid.map { id =>
        SelectionSpec(
          factorId = id,
          params = intMapField(b, "params"),
          topK = intField(b, "topK").getOrElse(5),
        )
      }
    }

  private def parseTiming(json: String): Option[TimingSpec] =
    val block = objectField(json, "timing")
    block.flatMap { b =>
      val sid = strField(b, "strategyId")
      sid.map(id => TimingSpec(id, intMapField(b, "params")))
    }

  private def strField(json: String, key: String): Option[String] =
    s""""$key"\\s*:\\s*"([^"]*)"""".r.findFirstMatchIn(json).map(_.group(1))

  private def intField(json: String, key: String): Option[Int] =
    s""""$key"\\s*:\\s*(\\d+)""".r.findFirstMatchIn(json).map(_.group(1).toInt)

  private def objectField(json: String, key: String): Option[String] =
    val pat = s""""$key"\\s*:\\s*(\\{[^}]*\\})""".r
    pat.findFirstMatchIn(json).map(_.group(1))

  private def intMapField(json: String, key: String): Map[String, Int] =
    objectField(json, key).map { inner =>
      """"(\w+)"\s*:\s*(\d+)""".r.findAllMatchIn(inner).map(m => m.group(1) -> m.group(2).toInt).toMap
    }.getOrElse(Map.empty)
