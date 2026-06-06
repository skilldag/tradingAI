package crquant.sdk

import io.circe.Json

/** T.plot 输入 — 对齐 BigQuant df 参数 */
sealed trait PlotInput

object PlotInput:
  final case class PanelFp(data: FeaturePanel) extends PlotInput
  final case class PanelHp(data: HistoryPanel) extends PlotInput
  final case class SeriesMap(cols: Map[String, Seq[Double]]) extends PlotInput
  final case class RawHighcharts(json: Json) extends PlotInput

final case class PlotParams(
    title: Option[String] = None,
    stock: Option[Boolean] = None,
    chartType: Option[String] = None,
    x: Option[String] = None,
    y: Option[Seq[String]] = None,
    candlestick: Boolean = false,
    panes: Option[Seq[Seq[String]]] = None,
    doublePrecision: Int = 4,
    instrument: Option[String] = None,
    options: Option[Json] = None,
)
