package crquant.actions

import munit.FunSuite
import java.nio.file.Files

class PendingConfirmIntegration extends FunSuite:

  test("confirm save_watchlist writes file"):
    val root  = Files.createTempDirectory("crq-pend")
    val store = new PendingStore()
    val qa    = new QuantActions(root, store)
    val p     = qa.propose(PendingKind.SaveWatchlist, Map("lines" -> "000001\n600519"), "写 watchlist")
    assert(!Files.exists(root.resolve("data/universe/watchlist.txt")))
    val r = qa.executePending(p.id)
    assert(r.ok, r.output)
    assert(Files.readString(root.resolve("data/universe/watchlist.txt")).contains("000001"))
