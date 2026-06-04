# 横截面智能选股 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 实现小池横截面动量选股：阶段 A 输出 topK 排名 CSV；阶段 B 月度调仓组合回测（等权、A 股费用、次日开盘成交）。

**Architecture:** `Universe` → `DataCatalog.loadMany(qfq)` → `MomentumFactor` → `CrossSectionRank` → `SelectionRunner` / `PortfolioBacktest`+`PortfolioBroker`。组合层单独 `PortfolioBroker`（多标的持仓），规则对齐 `AShareCostConfig`。

**Tech Stack:** Scala 3.8.3, Mill 1.1.2, munit；依赖已有 `DataCatalog`、`TradeCalendar`、`AShareCostConfig`

**Spec:** [docs/superpowers/specs/2026-06-05-stock-selection-design.md](../specs/2026-06-05-stock-selection-design.md)

---

## File map

| 文件 | 职责 |
|------|------|
| `scripts/template-watchlist.txt` | 可提交 git 的池子模板 |
| `crquant/selection/Factor.scala` | 因子接口 |
| `crquant/selection/MomentumFactor.scala` | 20 日动量 |
| `crquant/selection/RankResult.scala` | 排名结果 DTO |
| `crquant/selection/CrossSectionRank.scala` | topK 排序 |
| `crquant/selection/Universe.scala` | 读 watchlist + qfq 存在性 |
| `crquant/selection/SelectionRunner.scala` | 阶段 A 扫描 |
| `crquant/selection/RebalanceSchedule.scala` | 每月首个交易日 |
| `crquant/selection/PortfolioBroker.scala` | 多标的现金/持仓/T+1 |
| `crquant/selection/PortfolioBacktest.scala` | 阶段 B 回测 |
| `crquant/selection/PortfolioBacktestResult.scala` | 结果 DTO |
| `crquant/data/DataCatalog.scala` | 增加 `loadMany` |
| `examples/StockSelectionScan.scala` | CLI 阶段 A |
| `examples/StockSelectionBacktest.scala` | CLI 阶段 B |
| `test/.../MomentumFactorSpec.scala` | 单测 |
| `test/.../CrossSectionRankSpec.scala` | 单测 |
| `test/.../UniverseSpec.scala` | 单测 |
| `test/.../PortfolioBacktestSpec.scala` | 单测 |

---

## Task 1: watchlist 模板 + Universe

**Files:**
- Create: `scripts/template-watchlist.txt`
- Create: `crquant/src/crquant/selection/Universe.scala`
- Test: `crquant/test/src/crquant/selection/UniverseSpec.scala`

- [ ] **Step 1: 模板**

`scripts/template-watchlist.txt`（与 spec §3 一致）：

```text
# crquant starter watchlist — copy to data/universe/watchlist.txt
000001
600519
600036
601318
000858
002594
601012
300750
600900
601888
```

- [ ] **Step 2: 失败测试（单函数）**

```scala
package crquant.selection

import munit.FunSuite
import java.nio.file.Files

class UniverseSpec extends FunSuite:
  test("parse watchlist skips comments and blanks"):
    val f = Files.createTempFile("wl", ".txt")
    Files.writeString(f, "# hi\n000001\n\n600519\n")
    val r = Universe.load(f)
    assertEquals(r.symbols, Seq("000001", "600519"))
```

- [ ] **Step 3: Universe.scala**

```scala
package crquant.selection

import crquant.data.{AdjustKind, DataCatalog}
import java.nio.file.{Files, Path}

final case class UniverseResult(symbols: Seq[String], skipped: Seq[String])

object Universe:
  def load(path: Path, dataRoot: Path = DataCatalog.defaultDataRoot): UniverseResult =
    if !Files.exists(path) then throw new java.io.FileNotFoundException(path.toString)
    val raw = Files.readString(path).linesIterator.map(_.trim).filter(_.nonEmpty)
      .filterNot(_.startsWith("#")).toSeq
    require(raw.size >= 2, s"watchlist needs >= 2 symbols: $path")
    val cat = DataCatalog.load(dataRoot)
    val (ok, bad) = raw.partition(sym => Files.exists(cat.resolvePath(sym, AdjustKind.Qfq)))
    UniverseResult(ok, bad)
```

- [ ] **Step 4:** `mill crquant.test` → `UniverseSpec` 通过

---

## Task 2: Factor + MomentumFactor

**Files:**
- Create: `crquant/src/crquant/selection/Factor.scala`
- Create: `crquant/src/crquant/selection/MomentumFactor.scala`
- Test: `crquant/test/src/crquant/selection/MomentumFactorSpec.scala`

- [ ] **Step 1: 失败测试**

```scala
package crquant.selection

import crquant.data.{Bar, TimeSeries}
import java.time.Instant
import munit.FunSuite

class MomentumFactorSpec extends FunSuite:
  test("momentum20 on rising closes"):
    val t0 = Instant.parse("2024-01-01T00:00:00Z")
    val bars = (0 to 20).map(i => Bar(t0.plusSeconds(86400L * i), 100 + i, 0, 0, 100 + i, 1)).toVector
    val ts = TimeSeries("T", bars)
    val f = MomentumFactor(20)
    val asOf = bars.last.time
    val s = f.score(ts, asOf).get
    assert(s > 0.15 && s < 0.25)
```

- [ ] **Step 2: 实现**

```scala
// Factor.scala
package crquant.selection
import crquant.data.TimeSeries
import java.time.Instant
trait Factor:
  def name: String
  def score(series: TimeSeries, asOf: Instant): Option[Double]

// MomentumFactor.scala
package crquant.selection
import crquant.data.TimeSeries
import java.time.Instant
final case class MomentumFactor(lookbackDays: Int = 20) extends Factor:
  def name: String = s"momentum$lookbackDays"
  def score(series: TimeSeries, asOf: Instant): Option[Double] =
    val bars = series.bars
    val idx = bars.indexWhere(_.time == asOf)
    if idx < 0 || idx < lookbackDays then None
    else
      val c0 = bars(idx - lookbackDays).close
      val c1 = bars(idx).close
      if c0 <= 0 then None else Some(c1 / c0 - 1.0)
```

- [ ] **Step 3:** `mill crquant.test` → `MomentumFactorSpec` 通过

---

## Task 3: CrossSectionRank + RankResult

**Files:**
- Create: `crquant/src/crquant/selection/RankResult.scala`
- Create: `crquant/src/crquant/selection/CrossSectionRank.scala`
- Test: `crquant/test/src/crquant/selection/CrossSectionRankSpec.scala`

- [ ] **Step 1: 失败测试**

```scala
test("rank desc and take top2"):
  val scores = Map("A" -> 0.1, "B" -> 0.3, "C" -> 0.2)
  val r = CrossSectionRank.rank(scores, topK = 2, asOf = Instant.EPOCH, skipped = Seq.empty)
  assertEquals(r.top, Seq("B", "C"))
  assertEquals(r.ranked.head._1, "B")
```

- [ ] **Step 2: 实现**

```scala
// RankResult.scala
final case class RankResult(
    asOf: Instant,
    ranked: Vector[(symbol: String, score: Double, rank: Int)],
    top: Vector[String],
    skipped: Vector[String],
    factorName: String
)

// CrossSectionRank.scala
object CrossSectionRank:
  def rank(
      scores: Map[String, Double],
      topK: Int,
      asOf: Instant,
      skipped: Seq[String],
      factorName: String = "momentum"
  ): RankResult =
    val valid = scores.filter { case (_, v) => !v.isNaN }.toSeq.sortBy(-_._2)
    val ranked = valid.zipWithIndex.map { case ((sym, sc), i) => (sym, sc, i + 1) }.toVector
    val top = ranked.take(topK.max(0)).map(_._1)
    RankResult(asOf, ranked, top, skipped.toVector, factorName)
```

- [ ] **Step 3:** `mill crquant.test` 通过

---

## Task 4: SelectionRunner + StockSelectionScan（阶段 A）

**Files:**
- Create: `crquant/src/crquant/selection/SelectionRunner.scala`
- Create: `crquant/src/examples/StockSelectionScan.scala`

- [ ] **Step 1: SelectionRunner**

```scala
package crquant.selection

import crquant.data.{AdjustKind, DataCatalog, DataLoader}
import java.nio.file.{Files, Path}
import java.time.{Instant, LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter

object SelectionRunner:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")

  def run(
      universePath: Path,
      asOf: Option[Instant] = None,
      topK: Int = 5,
      lookback: Int = 20,
      dataRoot: Path = DataCatalog.defaultDataRoot
  ): RankResult =
    val uni = Universe.load(universePath, dataRoot)
    val factor = MomentumFactor(lookback)
    val feeds = DataCatalog.load(dataRoot).loadMany(uni.symbols, AdjustKind.Qfq)
    val asOfInst = asOf.getOrElse(latestCommonDate(feeds))
    val scores = feeds.flatMap { case (sym, ts) => factor.score(ts, asOfInst).map(sym -> _) }
    CrossSectionRank.rank(scores, topK, asOfInst, uni.skipped, factor.name)

  def writeCsv(result: RankResult, out: Path): Unit =
    Files.createDirectories(out.getParent)
    val header = "rank,symbol,score,factor"
    val lines = result.ranked.map { case (sym, sc, rk) => s"$rk,$sym,$sc,${result.factorName}" }
    Files.writeString(out, (header +: lines).mkString("\n") + "\n")

  private def latestCommonDate(feeds: Map[String, crquant.data.TimeSeries]): Instant =
    feeds.values.map(_.bars.last.time).minBy(_.toEpochMilli)
```

- [ ] **Step 2: DataCatalog.loadMany**（Task 5 可先做；此处依赖）

见 Task 5。

- [ ] **Step 3: StockSelectionScan**

```scala
package examples
import crquant.selection.SelectionRunner
import crquant.data.DataCatalog
import java.nio.file.Path
import java.time.{LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter

object StockSelectionScan:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")
  def main(args: Array[String]): Unit =
    val topK = args.lift(0).flatMap(_.toIntOption).getOrElse(5)
    val asOf = args.lift(1).map(d => LocalDate.parse(d, Ymd).atStartOfDay(ZoneOffset.UTC).toInstant)
    val wl = Path.of("data/universe/watchlist.txt")
    val r = SelectionRunner.run(wl, asOf, topK)
    val out = DataCatalog.defaultDataRoot.resolve(f"universe/selection_${Ymd.format(r.asOf.atZone(ZoneOffset.UTC))}.csv")
    SelectionRunner.writeCsv(r, out)
    println(s"asOf=${r.asOf} factor=${r.factorName} top=$topK")
    r.top.foreach(sym => println(s"  $sym  ${r.ranked.find(_._1 == sym).map(_._2)}"))
    if r.skipped.nonEmpty then println(s"skipped: ${r.skipped.mkString(",")}")
    println(s"csv: $out")
```

- [ ] **Step 4:** 有本地 qfq 时手工跑；测试不依赖外网

---

## Task 5: DataCatalog.loadMany

**Files:**
- Modify: `crquant/src/crquant/data/DataCatalog.scala`

- [ ] **Step 1: 在 `DataCatalog` 类上增加**

```scala
def loadMany(
    symbols: Seq[String],
    adjust: AdjustKind = AdjustKind.Qfq,
    calendar: Option[TradeCalendar] = None
): Map[String, TimeSeries] =
  symbols.flatMap { sym =>
    val path = resolvePath(sym, adjust)
    if !Files.exists(path) then None
    else
      try
        var ts = DataLoader.loadCsv(sym, path)
        calendar.foreach(c => ts = TimeSeries(sym, c.alignBars(ts.bars)))
        Some(sym -> ts)
      catch case _: Exception => None
  }.toMap
```

- [ ] **Step 2:** `mill crquant.compile` 通过

---

## Task 6: RebalanceSchedule + PortfolioBroker

**Files:**
- Create: `crquant/src/crquant/selection/RebalanceSchedule.scala`
- Create: `crquant/src/crquant/selection/PortfolioBroker.scala`

- [ ] **Step 1: RebalanceSchedule**

```scala
package crquant.selection
import java.time.{Instant, ZoneOffset}
object RebalanceSchedule:
  /** 排序后的交易日中，每月首个交易日 */
  def monthlyFirstTradingDays(sortedDays: Vector[Instant]): Vector[Instant] =
    val seen = scala.collection.mutable.Set.empty[(Int, Int)]
    sortedDays.filter { t =>
      val d = t.atZone(ZoneOffset.UTC).toLocalDate
      val key = (d.getYear, d.getMonthValue)
      if seen.contains(key) then false
      else seen.add(key); true
    }
```

- [ ] **Step 2: PortfolioBroker**（核心字段）

```scala
final class PortfolioBroker(initialCash: Double, cost: AShareCostConfig):
  private var cash = initialCash
  private var pos = Map.empty[String, Int]
  private var boughtToday = Map.empty[String, Int]
  private var lastDay = -1L
  private val trades = Vector.newBuilder[crquant.backtest.Trade]
  private var pending = Vector.empty[(String, crquant.backtest.PendingSide, Int)]

  def schedule(side: PendingSide, symbol: String, qty: Int): Unit = ...
  def fillAtOpen(symbol: String, bar: Bar): Unit = ... // 同 AShareBroker 规则，按 symbol
  def equityAtClose(prices: Map[String, Double]): Double =
    cash + pos.iterator.map { case (s, q) => q * prices.getOrElse(s, 0.0) }.sum
```

- T+1：`boughtToday(sym)` 当日买入量；换日清零。
- lot：`(qty / cost.lotSize) * cost.lotSize`
- 卖：`min(requested, pos(sym) - boughtToday(sym))`

---

## Task 7: PortfolioBacktest + 测试

**Files:**
- Create: `crquant/src/crquant/selection/PortfolioBacktestResult.scala`
- Create: `crquant/src/crquant/selection/PortfolioBacktest.scala`
- Test: `crquant/test/src/crquant/selection/PortfolioBacktestSpec.scala`

- [ ] **Step 1: 失败测试（单函数，合成数据）**

```scala
test("monthly rebalance produces trades and equity curve"):
  // 2 symbols, 3 months of daily bars, monotonic up
  // topK=1 → 应发生换仓或持仓，tradeCount>=1, equityCurve.nonEmpty
```

用程序生成 2 标的 × 40 日 bars，跑 `PortfolioBacktest.run(...)` 断言。

- [ ] **Step 2: PortfolioBacktest 主循环**

```scala
object PortfolioBacktest:
  def run(
      feeds: Map[String, TimeSeries],
      topK: Int = 2,
      lookback: Int = 20,
      initialCash: Double = 100_000,
      cost: AShareCostConfig = AShareCostConfig.Default
  ): PortfolioBacktestResult =
    val days = unionSortedTradingDays(feeds)
    val rebDays = RebalanceSchedule.monthlyFirstTradingDays(days).toSet
    val broker = PortfolioBroker(initialCash, cost)
    val factor = MomentumFactor(lookback)
    val equity = Vector.newBuilder[Double]
    val log = Vector.newBuilder[(Instant, Vector[String])]
    var pendingRebalance: Option[Vector[String]] = None
    days.foreach { day =>
      // 1) 各标的若有 bar：fillAtOpen
      // 2) 若昨日设了 pendingRebalance：按等权开盘买入/卖出执行
      // 3) 若 day in rebDays：收盘算 topK → pendingRebalance = Some(top)
      val prices = closePrices(feeds, day)
      equity += broker.equityAtClose(prices)
    }
    // stats: Analyzer.fromEquity(equity, broker.trades)
```

**调仓细节（必须实现）**

- 信号日 `D` 收盘：对每只 `factor.score(ts, D)` → `topK`。
- 设 `target = topK`；`D+1` 开盘：
  - 卖出：`pos.keys` 中不在 `target` 的标的，全卖可卖数量。
  - 买入：`target` 中未持仓或需加仓；每只目标市值 `equity / topK`（用昨日收盘权益近似或开盘前现金+持仓市值）。

- [ ] **Step 3:** `mill crquant.test` → `PortfolioBacktestSpec` 通过

---

## Task 8: StockSelectionBacktest + README

**Files:**
- Create: `crquant/src/examples/StockSelectionBacktest.scala`
- Modify: `README.md`
- Modify: `docs/D-8-quant-data-design.md`（顶部链接 spec）

- [ ] **Step 1: 示例**

```scala
object StockSelectionBacktest:
  def main(args: Array[String]): Unit =
    val wl = Path.of("data/universe/watchlist.txt")
    val uni = Universe.load(wl)
    val feeds = DataCatalog.load().loadMany(uni.symbols, AdjustKind.Qfq)
    val cost = AShareCostConfig.loadFromMeta(DataCatalog.defaultDataRoot)
    val res = PortfolioBacktest.run(feeds, topK = 5, cost = cost)
    println(f"trades: ${res.stats.tradeCount} ret: ${res.stats.totalReturn * 100}%.2f%%")
```

- [ ] **Step 2: README 小节「智能选股」**

```markdown
## 智能选股（横截面动量）
cp scripts/template-watchlist.txt data/universe/watchlist.txt
# 确保 watchlist 内每只已有 data/daily/qfq/{code}.csv
mill crquant.runMain examples.StockSelectionScan 5
mill crquant.runMain examples.StockSelectionBacktest
```

- [ ] **Step 3:** 全量 `mill crquant.test` 通过

---

## Task 9（可选运维）: fetch-watchlist-qfq.sh

**Files:**
- Create: `scripts/fetch-watchlist-qfq.sh`

```bash
#!/usr/bin/env bash
set -euo pipefail
WL="${1:-data/universe/watchlist.txt}"
while read -r sym; do
  [[ "$sym" =~ ^# ]] && continue
  [[ -z "$sym" ]] && continue
  ./scripts/fetch-daily-curl.sh "$sym"
done < "$WL"
```

- [ ] 非阻塞验收；文档提及即可

---

## Spec coverage self-review

| Spec § | Task |
|--------|------|
| Universe / watchlist | 1 |
| Factor / Momentum | 2 |
| CrossSectionRank | 3 |
| SelectionRunner 阶段 A | 4 |
| loadMany | 5 |
| PortfolioBacktest 阶段 B | 6–7 |
| 示例 + README | 8 |
| fetch-watchlist 脚本 | 9 可选 |
| CompositeFactor / PE / TS | 非目标，未列入 |
| 单文件单 test 函数 | 各 Spec 遵守 |

---

## 执行选项

**Plan 已保存:** `docs/superpowers/plans/2026-06-05-stock-selection.md`

1. **Subagent-Driven（推荐）** — 每 Task 子代理 + 审查  
2. **Inline Execution** — 本会话按 Task 1→8 实现  

回复 **1** 或 **2** 开始写代码。
