package crquant.sdk

import crquant.data.{DataHub, SampleData}
import crquant.data.provider.MemoryFieldStore
import io.circe.parser
import java.nio.file.Files
import java.time.{Instant, LocalDate}
import munit.FunSuite

class StrategySdkPlotIntegration extends FunSuite:

  private val start   = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  private def testHub(days: Int = 10): DataHub =
    val feeds = Map("AAA" -> SampleData.dailyBars("AAA", start, days, seed = 1L))
    val cal   = MemoryFieldStore.calendarFromFeeds(feeds)
    val store = MemoryFieldStore.fromFeeds(cal, feeds)
    DataHub.forTest(cal, store)

  test("T.plot highcharts sdk and artifact list"):
    val hub   = testHub()
    val endLd = startLd.plusDays(9)
    val syms  = Seq("AAA")

    val panel = M.generalFeatureExtractor(syms, startLd, endLd, Seq("close_0", "close_5"))
      .getOrElse(fail("panel"))
      .data

    val hist = D.historyData(syms, startLd, endLd, Seq("open", "high", "low", "close"))
      .getOrElse(fail("history"))

    val tmp = Files.createTempDirectory("crquant-plot-hc")
    val ctx = PortfolioStrategyContext()
    ctx.setDataRoot(tmp, "test_strategy")

    val fpPath = T.plot(
      ctx,
      PlotInput.PanelFp(panel),
      PlotParams(
        title = Some("AAA features"),
        instrument = Some("AAA"),
        y = Some(Seq("close_0", "close_5")),
      ),
    ).getOrElse(fail("feature plot"))
    assert(Files.exists(fpPath))
    val fpJson = parser.parse(Files.readString(fpPath)).getOrElse(fail("parse fp"))
    assert(fpJson.hcursor.downField("schemaVersion").as[Int].contains(2))
    assert(fpJson.hcursor.downField("highcharts").downField("series").focus.isDefined)

    val csPath = T.plot(
      ctx,
      PlotInput.PanelHp(hist),
      PlotParams(
        title = Some("AAA ohlc"),
        instrument = Some("AAA"),
        candlestick = true,
      ),
    ).getOrElse(fail("candlestick plot"))
    val csJson = parser.parse(Files.readString(csPath)).getOrElse(fail("parse cs"))
    val seriesType = csJson.hcursor
      .downField("highcharts").downField("series").downArray
      .downField("type").as[String].getOrElse(fail("series type"))
    assertEquals(seriesType, "candlestick")

    val eqPath = T.plotEquity(ctx, Seq(startLd, startLd.plusDays(1)), Seq(1.0, 1.01))
      .getOrElse(fail("equity plot"))
    assert(Files.exists(eqPath))

    val listed = PlotArtifact.list(tmp, "test_strategy").getOrElse(fail("list"))
    assert(listed.size >= 3)

    val api = SdkRegistry.apiDocJson
    assert(api.contains("plot"))
    assert(api.contains("PlotInput.PanelFp"))
