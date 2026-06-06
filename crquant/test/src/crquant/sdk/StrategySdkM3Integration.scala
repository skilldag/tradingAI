package crquant.sdk

import crquant.data.{DataHub, SampleData}
import crquant.data.provider.MemoryFieldStore
import java.nio.file.{Files, Path}
import java.time.{Instant, LocalDate}
import java.util.stream.Collectors
import munit.FunSuite

class StrategySdkM3Integration extends FunSuite:

  private val start   = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  private def testHub(days: Int = 30, dataRoot: Path): DataHub =
    val feeds = Map(
      "AAA" -> SampleData.dailyBars("AAA", start, days, seed = 1L),
      "BBB" -> SampleData.dailyBars("BBB", start, days, seed = 2L),
    )
    val cal   = MemoryFieldStore.calendarFromFeeds(feeds)
    val store = MemoryFieldStore.fromFeeds(cal, feeds)
    DataHub.forTest(cal, store, dataRoot)

  test("transform shift cached and userFeature research chain"):
    val tmp   = Files.createTempDirectory("crquant-m3")
    val hub   = testHub(dataRoot = tmp)
    val syms  = Seq("AAA", "BBB")
    val endLd = startLd.plusDays(29)
    val day1  = startLd.plusDays(1)

    val n1 = M.generalFeatureExtractor(syms, startLd, endLd, Seq("close_0", "close_1"))
      .getOrElse(fail("n1"))
    val rawClose = n1.data.rows.find(_.date == day1).flatMap(_.features.get("close_0"))
      .getOrElse(fail("close_0"))

    val shifted = M.shift(n1.data, "close_0", 1, Some("lag1")).getOrElse(fail("shift"))
    val lagRow  = shifted.data.rows.find(r => r.date == day1 && r.instrument == "AAA").getOrElse(fail("lag row"))
    val prevRow = n1.data.rows.find(r => r.date == startLd && r.instrument == "AAA").getOrElse(fail("prev"))
    assertEqualsDouble(lagRow.features("lag1"), prevRow.features("close_0"), 1e-9)

    val derived = M.derivedFeatureExtractor(n1.data, Seq("shift(close_0,1)", "close_0 * 100"))
      .getOrElse(fail("derived"))
    assert(derived.data.rows.exists(_.features.contains("shift(close_0,1)")))
    assert(derived.data.rows.exists(r => r.features.get("close_0*100").exists(_ > rawClose * 50)))

    val transformed = M.transform(
      derived.data,
      TransformConfig(
        dropNull = true,
        clipLower = Some(0),
        columnRules = T.stockRankerDefaultRules,
      ),
    ).getOrElse(fail("transform"))
    assert(transformed.data.rows.nonEmpty)
    val scaled = transformed.data.rows.find(_.date == day1).flatMap(_.features.get("close_0"))
      .getOrElse(fail("scaled close"))
    assertEqualsDouble(scaled, rawClose * 100, 0.01)

    val cached1 = M.cachedGeneralFeatureExtractor(syms, startLd, endLd, Seq("close_0"))
      .getOrElse(fail("cached1"))
    val cacheDir = tmp.resolve("sdk-cache/generalFeatureExtractor")
    assert(Files.isDirectory(cacheDir))
    val cacheFiles = Files.list(cacheDir).collect(Collectors.toList())
    assert(cacheFiles.size() >= 1)
    val cached2 = M.cachedGeneralFeatureExtractor(syms, startLd, endLd, Seq("close_0"))
      .getOrElse(fail("cached2"))
    assertEquals(cached1.data.rows.size, cached2.data.rows.size)

    val user = M.userFeatureExtractor(n1.data, Seq("zscore_close_0")).getOrElse(fail("user"))
    val day1Scores = user.data.rows.filter(_.date == day1).flatMap(_.features.get("zscore_close_0"))
    assert(day1Scores.nonEmpty)
    assertEqualsDouble(day1Scores.sum / day1Scores.size, 0.0, 1e-9)

    val filtered = M.filter(transformed.data, "close_0 > 0").getOrElse(fail("filter"))
    assert(filtered.data.rows.nonEmpty)

    val json = SdkRegistry.apiDocJson
    assert(json.contains("transform"))
    assert(json.contains("cachedGeneralFeatureExtractor"))
    assert(json.contains("userFeatureExtractor"))

    hub // keep reference
