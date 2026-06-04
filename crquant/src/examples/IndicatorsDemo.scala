package examples

import crquant.data.SampleData
import crquant.indicators.*
import java.time.Instant

object IndicatorsDemo:
  def main(args: Array[String]): Unit =
    val ts = SampleData.dailyBars("AAPL", Instant.parse("2023-01-03T00:00:00Z"), 252)
    val c  = ts.closes

    val fast = c.sma(5)
    val slow = c.sma(20)
    val rsi  = c.rsi(14)
    val bb   = c.bollinger(20, 2.0)
    val m    = c.macd(12, 26, 9)
    val atr  = ts.atr(14)

    val i = ts.length - 1
    println("=== crquant Phase 2: IndicatorsDemo ===")
    println(f"bars:       ${ts.length}")
    println(f"close:      ${c(i)}%.4f")
    println(f"sma5/sma20: ${fast(i)}%.4f / ${slow(i)}%.4f")
    println(f"rsi14:      ${rsi(i)}%.4f")
    println(f"bb mid:     ${bb.mid(i)}%.4f")
    println(f"macd hist:  ${m.hist(i)}%.6f")
    println(f"atr14:      ${atr(i)}%.4f")
