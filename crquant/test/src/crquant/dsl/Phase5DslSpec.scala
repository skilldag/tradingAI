package crquant.dsl

import crquant.backtest.Cerebro
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData
import java.time.Instant
import munit.FunSuite

class Phase5DslSpec extends FunSuite:

  test("macro and block dsl match hand-written SmaCross"):
    val data = SampleData.dailyBars("T", Instant.parse("2023-01-03T00:00:00Z"), 120, seed = 99L)

    val hand  = Cerebro.run(data, SmaCross(5, 20, 50), commissionRate = 0.0)
    val macroRun = Cerebro.run(data, def_strategy.smaCross("T", 5, 20, 50), commissionRate = 0.0)
    val block = Cerebro.run(
      data,
      StrategyDsl.build { b =>
        b.intParam("fast", 5)
        b.intParam("slow", 20)
        b.intParam("size", 50)
      },
      commissionRate = 0.0
    )

    assertEquals(macroRun.equityCurve, hand.equityCurve)
    assertEquals(block.equityCurve, hand.equityCurve)
    assertEquals(macroRun.stats.tradeCount, hand.stats.tradeCount)

  test("compile-time rejects invalid fast slow"):
    assert(
      compileErrors("""
        import crquant.dsl.def_strategy
        def_strategy.smaCross("X", fast = 20, slow = 5, size = 10)
      """).contains("fast")
    )
