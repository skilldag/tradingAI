package crquant.actions

import munit.FunSuite
import java.nio.file.{Files, Paths}

class QuantActionsPoolStatusIntegration extends FunSuite:

  test("pool status lists symbols and ready flags when qlib present") {
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib.resolve("features/sh600519")), "skip: no ~/Downloads/qlib_bin")
    val root = Paths.get(sys.props.getOrElse("user.dir", ".")).toAbsolutePath.normalize
    assume(Files.isRegularFile(root.resolve("data/universe/watchlist.txt")), "skip: no watchlist")
    val json = QuantActions.poolStatusJson(root)
    assert(json.contains(""""pool":["""), clue = json.take(120))
    assert(json.contains(""""ready":"""), clue = json)
    assert(json.contains("600519") || json.contains("000001"), clue = json.take(200))
  }
