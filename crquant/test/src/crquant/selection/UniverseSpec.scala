package crquant.selection

import munit.FunSuite
import java.nio.file.Files

class UniverseSpec extends FunSuite:

  test("parse watchlist skips comments and blanks"):
    val f = Files.createTempFile("wl", ".txt")
    Files.writeString(f, "# hi\n000001\n\n600519\n")
    val dir = Files.createTempDirectory("data-root")
    val qfq = dir.resolve("daily/qfq")
    Files.createDirectories(qfq)
    val line = "time,open,high,low,close,volume\n2024-01-01T00:00:00Z,1,1,1,1,1\n"
    Files.writeString(qfq.resolve("000001.csv"), line)
    Files.writeString(qfq.resolve("600519.csv"), line)
    val r = Universe.load(f, dir)
    assertEquals(r.symbols, Seq("000001", "600519"))
    assertEquals(r.skipped, Seq.empty)
