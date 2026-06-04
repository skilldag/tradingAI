package crquant.actions

import munit.FunSuite

class PendingStoreIntegration extends FunSuite:

  test("add list confirm removes pending"):
    val store = new PendingStore()
    val p     = store.add(PendingKind.SaveWatchlist, "写 watchlist", Map("lines" -> "000001\n600519"))
    assertEquals(store.list().map(_.id), Seq(p.id))
    assert(store.remove(p.id))
    assertEquals(store.list().size, 0)
