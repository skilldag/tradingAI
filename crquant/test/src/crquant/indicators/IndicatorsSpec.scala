package crquant.indicators

import crquant.data.SampleData
import java.time.Instant
import munit.FunSuite

/** Phase 2 集成测试：手工基准校验指标 */
class IndicatorsSpec extends FunSuite:

  private def assertClose(actual: Double, expected: Double, eps: Double = 1e-9): Unit =
    if expected.isNaN then assert(actual.isNaN)
    else assertEqualsDouble(actual, expected, eps)

  test("sma ema rsi bollinger atr macd match hand-computed benchmarks"):
    val data = Vector(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)

    val sma3 = data.sma(3)
    assert(sma3(0).isNaN && sma3(1).isNaN)
    assertClose(sma3(2), 2.0)
    assertClose(sma3(3), 3.0)
    assertClose(sma3(5), 5.0)

    val ema3 = data.ema(3)
    assertClose(ema3(2), 2.0)
    assertClose(ema3(3), 3.0)
    assertClose(ema3(5), 5.0)

    val rsi2 = Vector(10.0, 11.0, 12.0, 11.0).rsi(2)
    assert(rsi2(0).isNaN && rsi2(1).isNaN)
    assertClose(rsi2(2), 100.0)
    assertClose(rsi2(3), 50.0)

    val bb = data.bollinger(3, 2.0)
    assertClose(bb.mid(2), 2.0)
    assertClose(bb.upper(2), 4.0)
    assertClose(bb.lower(2), 0.0)

    val high  = Vector(12.0, 13.0, 14.0, 13.5)
    val low   = Vector(10.0, 11.0, 12.0, 12.5)
    val close = Vector(11.0, 12.0, 13.0, 13.0)
    val atr2  = Indicators.atr(high, low, close, 2)
    assert(atr2(0).isNaN)
    assertClose(atr2(1), 2.0) // mean TR: (2+2)/2 at index 1? TR0=2 TR1=2 -> 2
    assertClose(atr2(2), 2.0)

    val dd = Vector(10.0, 12.0, 8.0).rollingMaxDrawdown(3)
    assert(dd(0).isNaN && dd(1).isNaN)
    assertClose(dd(2), 4.0 / 12.0)

    val ts    = SampleData.dailyBars("X", Instant.parse("2024-01-01T00:00:00Z"), 60)
    val slow  = ts.closes.sma(20)
    val chain = ts.closes.sma(5).ema(5) // 链式：仅首段 NaN，勿对含 NaN 的 sma 再 ema
    val m     = ts.closes.macd(12, 26, 9)
    assert(slow.length == ts.length)
    assert(!slow.last.isNaN)
    assert(!chain.last.isNaN)
    assert(!m.hist.last.isNaN)
