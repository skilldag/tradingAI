package crquant.research

import crquant.selection.PortfolioTrade
import crquant.backtest.Side
import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.parser.*
import io.circe.syntax.*
import java.time.Instant

object ResearchJson:

  given Encoder[Instant] = Encoder.encodeString.contramap(_.toString)
  given Decoder[Instant] = Decoder.decodeString.emap { s =>
    try Right(Instant.parse(s))
    catch case _: Exception => Left(s"invalid instant: $s")
  }

  given Encoder[Side] = Encoder.encodeString.contramap(_.toString)
  given Decoder[Side] = Decoder.decodeString.emap {
    case "Buy"  => Right(Side.Buy)
    case "Sell" => Right(Side.Sell)
    case other  => Left(s"invalid side: $other")
  }

  given Encoder[PortfolioTrade] = deriveEncoder
  given Decoder[PortfolioTrade] = deriveDecoder
  given Encoder[TradesArtifact] = deriveEncoder
  given Decoder[TradesArtifact] = deriveDecoder

  given Encoder[RunParams] = deriveEncoder
  given Decoder[RunParams] = deriveDecoder
  given Encoder[RunStats] = deriveEncoder
  given Decoder[RunStats] = deriveDecoder
  given Encoder[RunArtifacts] = deriveEncoder
  given Decoder[RunArtifacts] = deriveDecoder
  given Encoder[AgentLink] = deriveEncoder
  given Decoder[AgentLink] = deriveDecoder
  given Encoder[ResearchRun] = deriveEncoder
  given Decoder[ResearchRun] = deriveDecoder
  given Encoder[EquityCurveArtifact] = deriveEncoder
  given Decoder[EquityCurveArtifact] = deriveDecoder

  def encodeRun(run: ResearchRun): String =
    run.asJson.spaces2

  def runCompact(run: ResearchRun): String =
    run.asJson.noSpaces

  def curveCompact(curve: EquityCurveArtifact): String =
    curve.asJson.noSpaces

  def decodeRun(json: String): Either[String, ResearchRun] =
    decode[ResearchRun](json).left.map(_.getMessage)

  def encodeCurve(curve: EquityCurveArtifact): String =
    curve.asJson.spaces2

  def decodeCurve(json: String): Either[String, EquityCurveArtifact] =
    decode[EquityCurveArtifact](json).left.map(_.getMessage)

  def runsListJson(runs: List[ResearchRun]): String =
    runs.asJson.noSpaces

  def noteFromPatch(body: String): Option[String] =
    decode[JsonObject](body).toOption.flatMap(_.apply("note")).flatMap(_.asString)

  def encodeTrades(artifact: TradesArtifact): String =
    artifact.asJson.spaces2

  def decodeTrades(json: String): Either[String, TradesArtifact] =
    decode[TradesArtifact](json).left.map(_.getMessage)

  def tradesCompact(trades: Vector[PortfolioTrade]): String =
    trades.asJson.noSpaces
