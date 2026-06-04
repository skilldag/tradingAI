package crquant.selection

import java.time.Instant
import munit.FunSuite

class CrossSectionRankSpec extends FunSuite:

  test("rank desc and take top2"):
    val scores = Map("A" -> 0.1, "B" -> 0.3, "C" -> 0.2)
    val r      = CrossSectionRank.rank(scores, topK = 2, asOf = Instant.EPOCH, skipped = Seq.empty)
    assertEquals(r.top, Vector("B", "C"))
    assertEquals(r.ranked.head.symbol, "B")
