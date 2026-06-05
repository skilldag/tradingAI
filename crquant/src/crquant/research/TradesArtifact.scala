package crquant.research

import crquant.selection.PortfolioTrade
import java.nio.file.{Files, Path}

final case class TradesArtifact(
    runId: String,
    trades: Vector[PortfolioTrade],
    schemaVersion: Int = 1
)

object TradesArtifact:

  def tradesDir(dataRoot: Path): Path =
    ResearchStore.researchRoot(dataRoot).resolve("trades")

  def tradesPath(dataRoot: Path, runId: String): Path =
    tradesDir(dataRoot).resolve(s"$runId.json")

  def write(dataRoot: Path, artifact: TradesArtifact): Unit =
    Files.createDirectories(tradesDir(dataRoot))
    Files.writeString(tradesPath(dataRoot, artifact.runId), ResearchJson.encodeTrades(artifact))

  def read(dataRoot: Path, runId: String): Option[TradesArtifact] =
    val path = tradesPath(dataRoot, runId)
    if !Files.exists(path) then None
    else ResearchJson.decodeTrades(Files.readString(path)).toOption
