package crquant.sdk

import crquant.data.{DataHub, SampleData}
import crquant.data.provider.MemoryFieldStore
import crquant.selection.MomentumFactor
import java.time.{Instant, LocalDate, ZoneOffset}
import munit.FunSuite

class StrategySdkDIntegration extends FunSuite:

  private val start   = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  private def testHub(days: Int = 30): DataHub =
    val feeds = Map(
      "AAA" -> SampleData.dailyBars("AAA", start, days, seed = 1L),
      "BBB" -> SampleData.dailyBars("BBB", start, days, seed = 2L),
    )
    val cal   = MemoryFieldStore.calendarFromFeeds(feeds)
    val store = MemoryFieldStore.fromFeeds(cal, feeds)
    DataHub.forTest(cal, store)

  test("D bulk and factorValues align with FactorCatalog"):
    val hub   = testHub()
    val syms  = Seq("AAA", "BBB")
    val endLd = startLd.plusDays(29)

    val days = D.tradingDays(startLd, endLd).getOrElse(fail("tradingDays"))
    assert(days.nonEmpty)
    assert(days == days.sorted)

    val hist = D.historyData(syms, startLd, endLd, Seq("close")).getOrElse(fail("historyData"))
    assert(hist.rows.nonEmpty)

    val feat = D.features(syms, startLd, endLd, Seq("close_0", "close_1")).getOrElse(fail("features"))
    assert(feat.rows.nonEmpty)
    val day25 = startLd.plusDays(25)
    val row25 = feat.rows.find(r => r.instrument == "AAA" && r.date == day25)
    val row24 = feat.rows.find(r => r.instrument == "AAA" && r.date == startLd.plusDays(24))
    (row25, row24) match
      case (Some(a), Some(b)) =>
        assert(a.features("close_1") == b.features("close_0"))
      case _ => fail("missing lag rows")

    val asOf = start.plus(java.time.Duration.ofDays(25))
    val col  = "momentum_20"
    val panel = D.factorValues(syms, startLd, endLd, "momentum", 20).getOrElse(fail("factorValues"))
    val fv    = panel.rows.find(r => r.instrument == "AAA" && r.date == day25).flatMap(_.features.get(col))
    val storeScore = MomentumFactor(20).scoreFromStore(hub.store, "AAA", asOf)
    assert(fv.zip(storeScore).exists { case (a, b) => math.abs(a - b) < 1e-9 })

    val ranked = crquant.sdk.ExprEvalSelection.rankExpr("momentum", 20, hub.store, syms, asOf, topK = 1)
    assert(ranked.top(1).nonEmpty)
    panel.rows
      .filter(r => r.date == day25)
      .maxByOption(_.features.getOrElse(col, Double.MinValue))
      .foreach(top => assert(ranked.top(1).contains(top.instrument)))

    D.features(syms, startLd, endLd, Seq("foo_0")).left.foreach(e => assert(e.contains("unknown")))
    D.factorValues(syms, startLd, endLd, "bad", 20).left.foreach(e => assert(e.contains("未注册")))

    val json = SdkRegistry.apiDocJson
    assert(json.contains("factorValues"))
    assert(json.contains("featureSyntax"))
