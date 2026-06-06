package crquant.sdk

import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.parser.*
import io.circe.syntax.*
import java.time.LocalDate

final case class FeatureRowDto(
    date: String,
    instrument: String,
    features: Map[String, Double],
)

final case class FeaturePanelDto(
    rows: Vector[FeatureRowDto],
    groupedByInstrument: Boolean,
)

object FeaturePanelCodec:

  private given Encoder[FeatureRowDto]   = deriveEncoder
  private given Decoder[FeatureRowDto]   = deriveDecoder
  private given Encoder[FeaturePanelDto] = deriveEncoder
  private given Decoder[FeaturePanelDto] = deriveDecoder

  def encode(panel: FeaturePanel): String =
    toDto(panel).asJson.spaces2

  def decode(json: String): Either[String, FeaturePanel] =
    parse(json).flatMap(_.as[FeaturePanelDto]).left.map(_.getMessage).map(fromDto)

  private def toDto(panel: FeaturePanel): FeaturePanelDto =
    FeaturePanelDto(
      panel.rows.map(r => FeatureRowDto(r.date.toString, r.instrument, r.features)),
      panel.groupedByInstrument,
    )

  private def fromDto(dto: FeaturePanelDto): FeaturePanel =
    FeaturePanel(
      dto.rows.map(r => FeatureRow(LocalDate.parse(r.date), r.instrument, r.features)),
      dto.groupedByInstrument,
    )
