package crquant.selection

import crquant.data.{Bar, TimeSeries}
import crquant.data.expr.{ExprEval, FactorCatalog}
import java.time.Instant
import munit.FunSuite

/** MomentumFactor.score 与 FactorExpr.Return 路径一致 */
class MomentumFactorExprIntegration extends FunSuite:

  test("score matches evalFromCloses Return path"):
    val t0   = Instant.parse("2024-01-01T00:00:00Z")
    val bars = (0 to 20).map(i => Bar(t0.plusSeconds(86400L * i), 100 + i, 0, 0, 100 + i, 1)).toVector
    val ts   = TimeSeries("T", bars)
    val asOf = bars.last.time
    val f    = MomentumFactor(20, "return")
    val expr = FactorCatalog.expr("return", 20).toOption.get
    val viaExpr =
      ExprEval.valueAt(
        ExprEval.evalFromCloses(ts.symbol, ts.bars.map(_.time), ts.bars.map(_.close), expr),
        asOf,
      )
    assertEquals(f.score(ts, asOf), viaExpr)
    assertEquals(f.name, "return20")
