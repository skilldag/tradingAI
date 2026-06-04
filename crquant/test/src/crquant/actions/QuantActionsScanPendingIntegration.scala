package crquant.actions

import crquant.data.{Bar, DataLoader, TimeSeries}
import munit.FunSuite
import java.nio.file.Files
import java.time.Instant

class QuantActionsScanPendingIntegration extends FunSuite:

  test("scan pending writes selection csv only after confirm"):
    val root = Files.createTempDirectory("crq-scan")
    val uni  = root.resolve("data/universe")
    val qfq  = root.resolve("data/daily/qfq")
    Files.createDirectories(uni)
    Files.createDirectories(qfq)
    Files.writeString(uni.resolve("watchlist.txt"), "AAA\nBBB\n")
    val t0 = Instant.parse("2024-01-01T00:00:00Z")
    def writeSeries(sym: String, slope: Double): Unit =
      val bars = (0 to 25).map(i => Bar(t0.plusSeconds(86400L * i), 100 + slope * i, 0, 0, 100 + slope * i, 1)).toVector
      DataLoader.writeCsv(qfq.resolve(s"$sym.csv"), TimeSeries(sym, bars))
    writeSeries("AAA", 1.0)
    writeSeries("BBB", 2.0)
    val store = new PendingStore()
    val qa    = new QuantActions(root, store)
    val p     = qa.propose(PendingKind.Scan, Map("topK" -> "1", "asOf" -> ""), "选股 Top1")
    val before = Files.list(uni).toArray.map(_.asInstanceOf[java.nio.file.Path]).count(_.getFileName.toString.startsWith("selection_"))
    assertEquals(before, 0)
    val r = qa.executePending(p.id)
    assert(r.ok, r.output)
    val after = Files.list(uni).toArray.map(_.asInstanceOf[java.nio.file.Path]).count(_.getFileName.toString.startsWith("selection_"))
    assert(after >= 1)
