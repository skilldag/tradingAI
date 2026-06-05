package crquant.selection

import munit.FunSuite
import java.nio.file.{Files, Path, Paths}

class UniverseSpec extends FunSuite:

  test("parse watchlist skips comments and blanks when qlib present") {
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib.resolve("features/sh600519")), "skip: no ~/Downloads/qlib_bin")
    val f = Files.createTempFile("wl", ".txt")
    Files.writeString(f, "# hi\n600519\n\n000001\n")
    val dataRoot = Paths.get(sys.props.getOrElse("user.dir", ".")).resolve("data")
    val r        = Universe.load(f, dataRoot)
    assert(r.symbols.contains("600519"))
    assert(r.symbols.contains("000001"))
    assertEquals(r.skipped, Seq.empty)
  }
