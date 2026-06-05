package crquant.selection

import crquant.data.{Bar, TimeSeries}
import java.time.Instant
import munit.FunSuite

class PortfolioBacktestSpec extends FunSuite:

  test("monthly rebalance produces trades and equity curve"):
    val t0 = Instant.parse("2023-01-01T00:00:00Z")
    def series(sym: String, base: Double, slope: Double): TimeSeries =
      val bars = (0 until 45).map { i =>
        val p = base + slope * i
        Bar(t0.plusSeconds(86400L * i), p, p, p, p, 1000)
      }.toVector
      TimeSeries(sym, bars)
    val feeds = Map(
      "AAA" -> series("AAA", 100, 1.0),
      "BBB" -> series("BBB", 100, 2.0)
    )
    val res = PortfolioBacktest.run(feeds, topK = 1, lookback = 5, initialCash = 100_000.0)
    assert(res.equityCurve.nonEmpty)
    assert(res.stats.tradeCount >= 1)
    assert(res.rebalanceLog.nonEmpty)

  test("universeOn limits rebalance candidates"):
    val t0 = Instant.parse("2023-01-01T00:00:00Z")
    def series(sym: String, slope: Double): TimeSeries =
      val bars = (0 until 45).map { i =>
        val p = 100 + slope * i
        Bar(t0.plusSeconds(86400L * i), p, p, p, p, 1000)
      }.toVector
      TimeSeries(sym, bars)
    val feeds = Map("AAA" -> series("AAA", 2.0), "BBB" -> series("BBB", 0.1))
    val onlyA = Some((_: Instant) => Set("AAA"))
    val res   = PortfolioBacktest.run(feeds, topK = 1, lookback = 1, universeOn = onlyA)
    val picks = res.rebalanceLog.filter(_._2.nonEmpty)
    assert(picks.nonEmpty)
    assert(picks.forall(_._2 == Vector("AAA")))
