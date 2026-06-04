package crquant.selection

import crquant.data.{Bar, TimeSeries}
import java.time.Instant
import munit.FunSuite

class MomentumFactorSpec extends FunSuite:

  test("momentum20 on rising closes"):
    val t0   = Instant.parse("2024-01-01T00:00:00Z")
    val bars = (0 to 20).map(i => Bar(t0.plusSeconds(86400L * i), 100 + i, 0, 0, 100 + i, 1)).toVector
    val ts   = TimeSeries("T", bars)
    val f    = MomentumFactor(20)
    val asOf = bars.last.time
    val s    = f.score(ts, asOf).get
    assert(s > 0.15 && s < 0.25)
