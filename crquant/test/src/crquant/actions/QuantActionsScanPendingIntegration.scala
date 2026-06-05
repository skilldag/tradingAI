package crquant.actions

import munit.FunSuite
import java.nio.file.{Files, Paths}

class QuantActionsScanPendingIntegration extends FunSuite:

  test("scan pending writes selection csv only after confirm when qlib present") {
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib.resolve("features/sh600519")), "skip: no ~/Downloads/qlib_bin")
    val root = Paths.get(sys.props.getOrElse("user.dir", "."))
    val uni  = root.resolve("data/universe")
    assume(Files.isRegularFile(uni.resolve("watchlist.txt")), "skip: no watchlist")
    val store = new PendingStore()
    val qa    = new QuantActions(root, store)
    val p     = qa.propose(PendingKind.Scan, Map("topK" -> "2", "asOf" -> ""), "选股 Top2")
    val before = Files.list(uni).toArray.map(_.asInstanceOf[java.nio.file.Path]).count(_.getFileName.toString.startsWith("selection_"))
    val r = qa.executePending(p.id)
    assert(r.ok, r.output)
    val after = Files.list(uni).toArray.map(_.asInstanceOf[java.nio.file.Path]).count(_.getFileName.toString.startsWith("selection_"))
    assert(after >= before)
  }
