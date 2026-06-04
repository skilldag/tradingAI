package crquant.actions

import munit.FunSuite
import java.nio.file.Files

class QuantActionsPoolStatusIntegration extends FunSuite:

  test("pool status lists symbols and hasQfq flags"):
    val root = Files.createTempDirectory("crq-shell")
    val uni  = root.resolve("data/universe")
    Files.createDirectories(uni)
    Files.writeString(uni.resolve("watchlist.txt"), "000001\n600519\n")
    Files.createDirectories(root.resolve("data/daily/qfq"))
    Files.writeString(root.resolve("data/daily/qfq/000001.csv"), "time,open,high,low,close,volume\n")
    val json = QuantActions.poolStatusJson(root)
    assert(json.contains(""""symbol":"000001""""))
    assert(json.contains(""""hasQfq":true"""))
    assert(json.contains("600519"))
