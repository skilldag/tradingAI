# Qlib 直读数据层 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 引擎直读 `qlib_bin`，移除 CSV/manifest 热路径；Provider + FactorExpr B 档算子。

**Architecture:** `QlibFieldStore → CalendarIndex → AlignedSeries → FactorExpr/ExprEval → DataHub → 回测/选股`。配置 `data/config.json` 替代 per-symbol manifest。一次性切换，无 CSV fallback。

**Tech Stack:** Scala 3.8.3, Mill 1.1.2, munit；现有 `QlibBinReader`、`QlibSymbols`

**OpenSpec:** `openspec/changes/feat-qlib-direct-read/`

**Spec:** `docs/superpowers/specs/2026-06-05-qlib-data-provider-design.md`

---

## File Map

| 文件 | 操作 | 职责 |
|------|------|------|
| `data/config/DataConfig.scala` | 新建 | qlib_root 解析 |
| `data/series/AlignedSeries.scala` | 新建 | 对齐后的 field 序列 |
| `data/provider/CalendarIndex.scala` | 新建 | calendar ↔ Instant ↔ idx |
| `data/provider/FieldStore.scala` | 新建 | trait |
| `data/provider/QlibFieldStore.scala` | 新建 | 读 bin |
| `data/expr/FactorExpr.scala` | 新建 | 表达式 ADT |
| `data/expr/ExprEval.scala` | 新建 | eval + RankCross |
| `data/DataHub.scala` | 新建 | 门面 |
| `data/TradeCalendar.scala` | 修改 | 从 CalendarIndex 加载 |
| `selection/MomentumFactor.scala` | 修改 | 用 Return |
| `selection/Universe.scala` | 修改 | DataHub.exists |
| `selection/SelectionRunner.scala` | 修改 | DataHub.loadMany |
| `data/qlib/QlibImporter.scala` | 删除 | |
| `data/store/CsvBarStore.scala` | 删除 | |
| `examples/ImportQlibData.scala` | 删除 | |
| `ui/DataDashboard.scala` | 修改 | 无 import/CSV |
| `test/.../DataHubIntegration.scala` | 新建 | 单集成测 |

---

## Task 1: DataConfig + CalendarIndex

**Files:**
- Create: `crquant/src/crquant/data/config/DataConfig.scala`
- Create: `crquant/src/crquant/data/provider/CalendarIndex.scala`
- Modify: `crquant/src/crquant/data/TradeCalendar.scala`

- [ ] **Step 1: CalendarIndex**

```scala
package crquant.data.provider

import crquant.data.qlib.QlibBinReader
import java.nio.file.Path
import java.time.{Instant, LocalDate, ZoneOffset}

object CalendarIndex:
  def load(qlibRoot: Path): CalendarIndex =
    val days = QlibBinReader.loadCalendar(qlibRoot)
    new CalendarIndex(days)

final class CalendarIndex private (private val days: Vector[String]):
  private val index: Map[String, Int] = days.zipWithIndex.toMap

  def size: Int = days.length
  def dayAt(i: Int): String = days(i)
  def indexOf(yyyyMmDd: String): Int = index.getOrElse(yyyyMmDd, -1)

  def toInstant(yyyyMmDd: String): Instant =
    val s = yyyyMmDd.trim
    LocalDate.of(s.substring(0,4).toInt, s.substring(5,7).toInt, s.substring(8,10).toInt)
      .atStartOfDay(ZoneOffset.UTC).toInstant

  def timesForRange(refStart: Int, length: Int): Vector[Instant] =
    (0 until length).map(i => toInstant(days(refStart + i))).toVector
```

- [ ] **Step 2: DataConfig**

```scala
package crquant.data.config

import java.nio.file.{Files, Path}

object DataConfig:
  final case class Settings(qlibRoot: Path, dataRoot: Path)

  def load(dataRoot: Path): Settings =
    val cfgFile = dataRoot.resolve("config.json")
    val root = sys.env.get("QLIB_DATA_ROOT")
      .filter(_.nonEmpty).map(Path.of(_))
      .orElse(readQlibRoot(cfgFile))
      .getOrElse(Path.of(System.getProperty("user.home"), "Downloads/qlib_bin"))
    Settings(root, dataRoot)

  private def readQlibRoot(path: Path): Option[Path] =
    if !Files.isRegularFile(path) then None
    else
      val text = Files.readString(path)
      val pat = """"qlib_root"\s*:\s*"([^"]+)"""".r
      pat.findFirstMatchIn(text).map(m => Path.of(m.group(1)))
```

- [ ] **Step 3: TradeCalendar.fromCalendarIndex**

```scala
def fromCalendarIndex(cal: CalendarIndex): TradeCalendar =
  new TradeCalendar(cal.dayAt(0) to cal.dayAt(cal.size - 1) map identity toSet)
// 或 CalendarIndex 暴露 allDays: Set[String]
```

- [ ] **Step 4:** `mill crquant.compile`

---

## Task 2: AlignedSeries + QlibFieldStore

**Files:**
- Create: `crquant/src/crquant/data/series/AlignedSeries.scala`
- Create: `crquant/src/crquant/data/provider/FieldStore.scala`
- Create: `crquant/src/crquant/data/provider/QlibFieldStore.scala`

- [ ] **Step 1: AlignedSeries**

```scala
package crquant.data.series

import java.time.Instant

final case class AlignedSeries(
    symbol: String,
    field: String,
    times: Vector[Instant],
    values: Vector[Double]
):
  require(times.length == values.length)
  def length: Int = values.length
```

- [ ] **Step 2: FieldStore trait + QlibFieldStore**

```scala
trait FieldStore:
  def loadField(symbol: String, field: String): AlignedSeries
  def exists(symbol: String): Boolean

final class QlibFieldStore(qlibRoot: Path, calendar: CalendarIndex) extends FieldStore:
  def exists(symbol: String): Boolean =
    crquant.data.qlib.QlibSymbols.exists(qlibRoot, symbol)

  def loadField(symbol: String, field: String): AlignedSeries =
    val code = crquant.data.qlib.QlibSymbols.toQlibCode(symbol)
    val raw  = crquant.data.qlib.QlibBinReader.readField(qlibRoot, code, field)
    val times = calendar.timesForRange(raw.refStart, raw.values.length)
    val vals  = raw.values.map(f => if java.lang.Float.isNaN(f) then Double.NaN else f.toDouble)
    AlignedSeries(symbol, field, times, vals.toVector)
```

- [ ] **Step 3:** `mill crquant.compile`

---

## Task 3: FactorExpr + ExprEval

**Files:**
- Create: `crquant/src/crquant/data/expr/FactorExpr.scala`
- Create: `crquant/src/crquant/data/expr/ExprEval.scala`

- [ ] **Step 1: FactorExpr ADT**

```scala
enum FactorExpr:
  case Field(name: String)
  case Ref(inner: FactorExpr, periods: Int)
  case Div(a: FactorExpr, b: FactorExpr)
  case Sub(a: FactorExpr, b: FactorExpr)
  case RollingMean(inner: FactorExpr, window: Int)
  case Return(inner: FactorExpr, periods: Int)
```

- [ ] **Step 2: ExprEval 单标的**

```scala
object ExprEval:
  def evalSeries(expr: FactorExpr, store: FieldStore, symbol: String): AlignedSeries =
    // Field → store.loadField
    // Ref → shift values（n>0 向过去：values(i) 取 values(i-n)）
    // Div/Sub → 逐元素（times 对齐同 symbol）
    // RollingMean → 窗口均值，前 w-1 为 NaN
    // Return → Div(inner, Ref(inner, n)) - 1 等价 Sub(Div(...), Const(1))

  def valueAt(series: AlignedSeries, asOf: Instant): Option[Double] =
    series.times.indexOf(asOf).filter(_ >= 0).map(series.values(_))
```

- [ ] **Step 3: RankCross**

```scala
def rankCross(
    expr: FactorExpr,
    store: FieldStore,
    symbols: Seq[String],
    asOf: Instant
): Vector[(String, Double)] =
  val scored = symbols.flatMap { sym =>
    valueAt(evalSeries(expr, store, sym), asOf).map(sym -> _)
  }
  // 按 score 降序，返回 (symbol, rankPct)
```

- [ ] **Step 4:** `mill crquant.compile`

---

## Task 4: DataHub + 集成测试

**Files:**
- Create: `crquant/src/crquant/data/DataHub.scala`
- Create: `crquant/test/src/crquant/data/DataHubIntegration.scala`

- [ ] **Step 1: DataHub**

```scala
object DataHub:
  def load(dataRoot: Path = Path.of("data")): DataHub =
    val cfg = DataConfig.load(dataRoot)
    val cal = CalendarIndex.load(cfg.qlibRoot)
    val store = QlibFieldStore(cfg.qlibRoot, cal)
    DataHub(cfg, cal, store)

final class DataHub(cfg: DataConfig.Settings, cal: CalendarIndex, store: QlibFieldStore):
  def exists(symbol: String): Boolean = store.exists(symbol)

  def bars(symbol: String): TimeSeries =
    val o = store.loadField(symbol, "open")
    val h = store.loadField(symbol, "high")
    val l = store.loadField(symbol, "low")
    val c = store.loadField(symbol, "close")
    val v = store.loadField(symbol, "volume")
    val bars = (0 until c.length).flatMap { i =>
      val oo, hh, ll, cc, vv = (o.values(i), h.values(i), l.values(i), c.values(i), v.values(i))
      if oo.isNaN || hh.isNaN || ll.isNaN || cc.isNaN || vv.isNaN then None
      else Some(Bar(c.times(i), oo, hh, ll, cc, vv))
    }.toVector
    TimeSeries(symbol, bars)

  def loadMany(symbols: Seq[String]): Map[String, TimeSeries] =
    symbols.flatMap(s => if exists(s) then try Some(s -> bars(s)) catch case _: Exception => None else None).toMap

  def evalCross(expr: FactorExpr, symbols: Seq[String], asOf: Instant): Vector[(String, Double)] =
    ExprEval.rankCross(expr, store, symbols, asOf)
```

- [ ] **Step 2: 集成测试**

```scala
class DataHubIntegration extends FunSuite:
  test("data hub bars and momentum rank when qlib_bin present") {
    val qlib = Paths.get(System.getProperty("user.home"), "Downloads/qlib_bin")
    assume(Files.isDirectory(qlib.resolve("features/sh600519")))
    val hub = DataHub.load(Paths.get(sys.props.getOrElse("user.dir", ".")).resolve("data"))
    val ts = hub.bars("600519")
    assert(ts.bars.nonEmpty)
    val asOf = ts.bars.last.time
    val ranked = hub.evalCross(FactorExpr.Return(FactorExpr.Field("close"), 5), Seq("600519", "000001"), asOf)
    assert(ranked.size >= 1)
  }
```

- [ ] **Step 3:** `mill crquant.test crquant.data.DataHubIntegration`

---

## Task 5: 消费方迁移

**Files:**
- Modify: `selection/Universe.scala`, `SelectionRunner.scala`
- Modify: `examples/MyCsvBacktest.scala`, `StockSelectionBacktest.scala`, `StockSelectionScan.scala`
- Modify: `selection/MomentumFactor.scala`

- [ ] **Step 1: Universe**

```scala
def load(path: Path, hub: DataHub): UniverseResult =
  // ...
  val (ok, bad) = raw.partition(hub.exists)
```

- [ ] **Step 2: SelectionRunner**

```scala
val hub = DataHub.load(dataRoot)
val feeds = hub.loadMany(uni.symbols)
```

- [ ] **Step 3: MomentumFactor** — 可选保留 trait，内部用 ExprEval；或 SelectionRunner 直接 evalCross

- [ ] **Step 4: examples** — `DataHub.load().bars(symbol)` 替代 `DataCatalog.loadSeries`

- [ ] **Step 5:** `mill crquant.test`

---

## Task 6: 删除 CSV 路径

**Files:**
- Delete: `QlibImporter.scala`, `ImportQlibData.scala`, `CsvBarStore.scala`
- Modify: `DataCatalog.scala` — 删除或最小化（若仍有测试依赖 manifest 解析，移入 test helper）
- Modify: `DataCatalogSpec.scala` — 删除或改为 DataConfig 测试

- [ ] **Step 1:** 删除文件，修编译错误
- [ ] **Step 2:** `grep -r QlibImporter loadSeries CsvBarStore` 清零引擎引用
- [ ] **Step 3:** `mill crquant.test`

---

## Task 7: UI / API / Agent

**Files:**
- Modify: `DataDashboard.scala`, `data.html`, `index.html`
- Modify: `LocalUiServer.scala`, `UiBackend.scala`, `QuantActions.scala`, `CrquantTools.scala`

- [ ] **Step 1:** 删 `importQlibJson`、`POST /api/data/import-qlib`
- [ ] **Step 2:** Dashboard JSON：`config.qlibRoot`、`watchlist` 直读 bin（无 hasCsv/manifest）
- [ ] **Step 3:** 删 UC1 / data 页导入按钮
- [ ] **Step 4:** Agent 改为「检查 watchlist 覆盖」工具（只读）
- [ ] **Step 5:** 手动 `make run` 验证 `/data`

---

## Task 8: 文档 + OpenSpec

- [ ] 更新 `README.md`、`USAGE-zh.md`、`openspec/specs/crquant.md`
- [ ] 勾选 `openspec/changes/feat-qlib-direct-read/tasks.md`
- [ ] `mill crquant.test` 全绿

---

## Spec Coverage Checklist

| Spec § | Task |
|--------|------|
| §2 分层 | Task 1–4 |
| §4 算子 | Task 3 |
| §5 数据流 | Task 4–5 |
| §6 Universe | Task 5 |
| §7 UI | Task 7 |
| §8 Agent | Task 7 |
| §10 测试 | Task 4 |

---

## Execution Handoff

Plan complete and saved to `docs/superpowers/plans/2026-06-05-qlib-data-provider.md`.

**Two execution options:**

1. **Subagent-Driven (recommended)** — 每 Task 派生子 agent，逐 Task review
2. **Inline Execution** — 本会话按 Task 顺序实现，checkpoint 验证

Which approach?
