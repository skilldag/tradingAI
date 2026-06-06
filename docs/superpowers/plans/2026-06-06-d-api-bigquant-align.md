# D API BigQuant 对齐 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 对齐 BigQuant [D/数据](https://bigquant.com/doc/data_introduction.html) bulk API（`tradingDays` / `instruments` / `historyData` / `features` / `factorValues`），保留 R8 回调层；用 `FactorCatalog` + `FactorExpr` 统一因子计算路径。

**Architecture:** `DDataHub` 持有 `DataHub` 绑定；原始滞后特征走 `FieldStore` + `CalendarIndex`；计算因子走 `FactorCatalog` → `ExprEval`；`M.rank` / `M.rankExpr` / `SelectionRunner` / `D.factorValues` 共用 Catalog。

**Tech Stack:** Scala 3 · qlib bin `FieldStore` · munit · `mill crquant.test`

**Spec:** [docs/superpowers/specs/2026-06-06-d-api-bigquant-align-design.md](../specs/2026-06-06-d-api-bigquant-align-design.md)

---

## File Map

| File | Responsibility |
|------|----------------|
| `sdk/SdkTypes.scala` | `Market`、`HistoryPanel`、`FeaturePanel` 等 |
| `data/provider/CalendarIndex.scala` | 区间交易日、按 lag 回退 index |
| `sdk/FactorCatalog.scala` | 白名单 factorId → `FactorExpr` |
| `sdk/DFeatureParser.scala` | `close_7` 解析 |
| `sdk/DDataHub.scala` | bind + bulk 读实现 |
| `sdk/DFactorValues.scala` | bulk 因子面板 |
| `sdk/SdkData.scala` | `object D` bulk 入口 |
| `sdk/ExprEvalSelection.scala` | 接 `FactorCatalog` |
| `sdk/PortfolioSdkRank.scala` | rank 路径统一 |
| `selection/MomentumFactor.scala` | 委托 `FactorExpr` |
| `selection/SelectionRunner.scala` | `DDataHub.bind` + Catalog |
| `sdk/StrategySdkRunner.scala` | `DDataHub.bind` |
| `sdk/SdkRegistry.scala` / `SdkTool.scala` | 文档 |
| `test/.../StrategySdkDIntegration.scala` | 集成测 |
| `test/.../TestMemoryFieldStore.scala` | 测试用内存 FieldStore |

---

### Task 1: Panel 类型与 Market 枚举

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkTypes.scala`

- [ ] **Step 1: 追加类型**

在 `SdkTypes.scala` 末尾（`RankResult` 之后）追加：

```scala
enum Market:
  case CnStockA

final case class HistoryRow(
    date: java.time.LocalDate,
    instrument: Symbol,
    values: Map[String, Double],
)

final case class HistoryPanel(
    rows: Vector[HistoryRow],
    groupedByInstrument: Boolean,
):
  def byInstrument: Map[Symbol, Vector[HistoryRow]] =
    rows.groupBy(_.instrument).withDefaultValue(Vector.empty)

final case class FeatureRow(
    date: java.time.LocalDate,
    instrument: Symbol,
    features: Map[String, Double],
)

final case class FeaturePanel(
    rows: Vector[FeatureRow],
    groupedByInstrument: Boolean,
):
  def byInstrument: Map[Symbol, Vector[FeatureRow]] =
    rows.groupBy(_.instrument).withDefaultValue(Vector.empty)
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 2: CalendarIndex 区间与 lag 辅助

**Files:**
- Modify: `crquant/src/crquant/data/provider/CalendarIndex.scala`

- [ ] **Step 1: 扩展 CalendarIndex**

在 `final class CalendarIndex` 内追加：

```scala
  def toLocalDate(yyyyMmDd: String): java.time.LocalDate =
    val s = yyyyMmDd.trim
    java.time.LocalDate.of(
      s.substring(0, 4).toInt,
      s.substring(5, 7).toInt,
      s.substring(8, 10).toInt,
    )

  def localDatesBetween(start: java.time.LocalDate, end: java.time.LocalDate): Vector[java.time.LocalDate] =
    days.flatMap { d =>
      val ld = toLocalDate(d)
      if !ld.isBefore(start) && !ld.isAfter(end) then Some(ld) else None
    }

  def indexOfInstant(asOf: Instant): Int =
    val key = f"${asOf.atZone(ZoneOffset.UTC).toLocalDate.getYear}%04d-" +
      f"${asOf.atZone(ZoneOffset.UTC).toLocalDate.getMonthValue}%02d-" +
      f"${asOf.atZone(ZoneOffset.UTC).toLocalDate.getDayOfMonth}%02d"
    indexOf(key)

  def lagIndex(dayIndex: Int, lag: Int): Int = dayIndex - lag
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 3: FactorCatalog

**Files:**
- Create: `crquant/src/crquant/sdk/FactorCatalog.scala`
- Modify: `crquant/src/crquant/sdk/SdkExprCatalog.scala`

- [ ] **Step 1: 新建 FactorCatalog.scala**

```scala
package crquant.sdk

import crquant.data.expr.FactorExpr

/** 白名单计算因子 → FactorExpr */
object FactorCatalog:

  def expr(factorId: String, lookback: Int): Either[String, FactorExpr] =
    SdkExprCatalog.parse(factorId).map { _ =>
      FactorExpr.Return(FactorExpr.Field("close"), lookback.max(1))
    }

  def columnName(factorId: String, lookback: Int): String =
    s"${factorId.trim.toLowerCase}_$lookback"
```

- [ ] **Step 2: SdkExprCatalog 保持 Allowed 不变**

确认 `Allowed = Set("momentum", "return")`，`parse` 逻辑不动。

- [ ] **Step 3: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 4: DFeatureParser

**Files:**
- Create: `crquant/src/crquant/sdk/DFeatureParser.scala`

- [ ] **Step 1: 实现解析**

```scala
package crquant.sdk

object DFeatureParser:

  private val LagField = raw"^(open|high|low|close|volume)_(\d+)$$".r
  val MaxLag = 120

  final case class LagField(field: String, lag: Int)

  def parseLagField(name: String): Either[String, LagField] =
    name.trim.toLowerCase match
      case LagField(f, lagStr) =>
        val lag = lagStr.toInt
        if lag < 0 || lag > MaxLag then Left(s"lag out of range 0..$MaxLag: $name")
        else Right(LagField(f, lag))
      case _ => Left(s"unknown feature field: $name")
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 5: DDataHub — bind + tradingDays + instruments

**Files:**
- Create: `crquant/src/crquant/sdk/DDataHub.scala`

- [ ] **Step 1: 骨架与 tradingDays**

```scala
package crquant.sdk

import crquant.data.DataHub
import crquant.data.qlib.QlibSymbols
import java.time.{Instant, LocalDate, ZoneOffset}

private[sdk] object DDataHub:
  private var hubOpt: Option[DataHub] = None

  def bind(hub: DataHub): Unit = hubOpt = Some(hub)

  def requireHub: Either[String, DataHub] =
    hubOpt.toRight("D bulk API: bind DataHub first (set QLIB_DATA_ROOT)")

  def tradingDays(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market,
  ): Either[String, Seq[LocalDate]] =
    if market != Market.CnStockA then Left(s"unsupported market: $market")
    else
      requireHub.map { hub =>
        if startDate.isAfter(endDate) then Seq.empty
        else hub.calendar.localDatesBetween(startDate, endDate)
      }

  def instrumentsBulk(
      startDate: LocalDate,
      endDate: LocalDate,
      market: Market,
  ): Either[String, Seq[Symbol]] =
    if market != Market.CnStockA then Left(s"unsupported market: $market")
    else
      requireHub.flatMap { hub =>
        val root = hub.qlibRoot
        val featDir = root.resolve("features")
        if !java.nio.file.Files.isDirectory(featDir) then Right(Seq.empty)
        else
          val syms =
            java.nio.file.Files.list(featDir).toArray.toSeq.flatMap { p =>
              val name = p.asInstanceOf[java.nio.file.Path].getFileName.toString
              val sym  = crquant.data.qlib.QlibSymbols.fromQlibCode(name)
              if hub.store.exists(sym) && hasCloseInRange(hub, sym, startDate, endDate) then Some(sym)
              else None
            }.sorted.distinct
          Right(syms)
      }

  private def hasCloseInRange(hub: DataHub, sym: String, start: LocalDate, end: LocalDate): Boolean =
    try
      val s   = hub.store.loadField(sym, "close")
      val idx = s.times.indexWhere { t =>
        val d = t.atZone(ZoneOffset.UTC).toLocalDate
        !d.isBefore(start) && !d.isAfter(end)
      }
      idx >= 0 && !s.values(idx).isNaN
    catch case _: Exception => false
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 6: DDataHub — historyData + features

**Files:**
- Modify: `crquant/src/crquant/sdk/DDataHub.scala`

- [ ] **Step 1: 追加 historyData / features**

在 `DDataHub` 内追加（复用 `parseHistoryField` 私有方法校验 open/high/low/close/volume）：

```scala
  private val HistoryFields = Set("open", "high", "low", "close", "volume")

  def historyData(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String],
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, HistoryPanel] =
    if frequency != Frequency.Daily then Left("historyData: only Daily supported in v1")
    else
      fields.foreach { f =>
        if !HistoryFields.contains(f.trim.toLowerCase) then return Left(s"unknown field: $f")
      }
      requireHub.map { hub =>
        val rows = instruments.flatMap { sym =>
          if !hub.store.exists(sym) then Vector.empty
          else
            val loaded = fields.map(f => f.toLowerCase -> hub.store.loadField(sym, f.toLowerCase)).toMap
            hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
              val inst = hub.calendar.toInstant(f"${ld.getYear}%04d-${ld.getMonthValue}%02d-${ld.getDayOfMonth}%02d")
              val vals = fields.map { f =>
                val s = loaded(f.toLowerCase)
                val i = s.times.indexOf(inst)
                val v = if i < 0 then Double.NaN else s.values(i)
                f.toLowerCase -> v
              }.toMap
              Some(HistoryRow(ld, sym, vals))
            }
        }
        HistoryPanel(rows.toVector, groupedByInstrument)
      }

  def features(
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      fields: Seq[String],
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, FeaturePanel] =
    if frequency != Frequency.Daily then Left("features: only Daily supported in v1")
    else
      fields.map(DFeatureParser.parseLagField) match
        case errs if errs.exists(_.isLeft) =>
          Left(errs.collectFirst { case Left(e) => e }.get)
        case parsed =>
          val lags = parsed.collect { case Right(l) => l }
          requireHub.map { hub =>
            val rows = instruments.flatMap { sym =>
              if !hub.store.exists(sym) then Vector.empty
              else
                val fieldSeries = lags.map(_.field).distinct.map(f => f -> hub.store.loadField(sym, f)).toMap
                hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
                  val dayKey = f"${ld.getYear}%04d-${ld.getMonthValue}%02d-${ld.getDayOfMonth}%02d"
                  val dayIdx = hub.calendar.indexOf(dayKey)
                  if dayIdx < 0 then None
                  else
                    val feats = lags.map { lf =>
                      val lagIdx = hub.calendar.lagIndex(dayIdx, lf.lag)
                      val v =
                        if lagIdx < 0 then Double.NaN
                        else
                          val s = fieldSeries(lf.field)
                          if lagIdx >= s.length then Double.NaN else s.values(lagIdx)
                      s"${lf.field}_${lf.lag}" -> v
                    }.toMap
                    Some(FeatureRow(ld, sym, feats))
                }
            }
            FeaturePanel(rows.toVector, groupedByInstrument)
          }
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 7: DFactorValues

**Files:**
- Create: `crquant/src/crquant/sdk/DFactorValues.scala`

- [ ] **Step 1: bulk 因子面板**

```scala
package crquant.sdk

import crquant.data.expr.ExprEval
import java.time.{Instant, LocalDate, ZoneOffset}

private[sdk] object DFactorValues:

  def compute(
      hub: crquant.data.DataHub,
      instruments: Seq[Symbol],
      startDate: LocalDate,
      endDate: LocalDate,
      factorId: String,
      lookback: Int,
      frequency: Frequency,
      groupedByInstrument: Boolean,
  ): Either[String, FeaturePanel] =
    if frequency != Frequency.Daily then Left("factorValues: only Daily supported in v1")
    else
      FactorCatalog.expr(factorId, lookback).map { expr =>
        val col = FactorCatalog.columnName(factorId, lookback)
        val rows = instruments.flatMap { sym =>
          if !hub.store.exists(sym) then Vector.empty
          else
            val series = ExprEval.evalSeries(expr, hub.store, sym)
            hub.calendar.localDatesBetween(startDate, endDate).flatMap { ld =>
              val inst = hub.calendar.toInstant(
                f"${ld.getYear}%04d-${ld.getMonthValue}%02d-${ld.getDayOfMonth}%02d",
              )
              val v = ExprEval.valueAt(series, inst).getOrElse(Double.NaN)
              Some(FeatureRow(ld, sym, Map(col -> v)))
            }
        }
        FeaturePanel(rows.toVector, groupedByInstrument)
      }
```

在 `DDataHub` 追加委托：

```scala
  def factorValues(...): Either[String, FeaturePanel] =
    requireHub.flatMap(h => DFactorValues.compute(h, instruments, startDate, endDate, factorId, lookback, frequency, groupedByInstrument))
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 8: SdkData bulk 入口

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkData.scala`

- [ ] **Step 1: 追加 bulk 方法（回调层不动）**

```scala
  def tradingDays(
      startDate: java.time.LocalDate,
      endDate: java.time.LocalDate,
      market: Market = Market.CnStockA,
  ): Either[String, Seq[java.time.LocalDate]] =
    DDataHub.tradingDays(startDate, endDate, market)

  def instruments(
      startDate: java.time.LocalDate,
      endDate: java.time.LocalDate,
      market: Market = Market.CnStockA,
  ): Either[String, Seq[Symbol]] =
    DDataHub.instrumentsBulk(startDate, endDate, market)

  def historyData(
      instruments: Seq[Symbol],
      startDate: java.time.LocalDate,
      endDate: java.time.LocalDate,
      fields: Seq[String] = Seq("open", "high", "low", "close", "volume"),
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, HistoryPanel] =
    DDataHub.historyData(instruments, startDate, endDate, fields, frequency, groupedByInstrument)

  def features(
      instruments: Seq[Symbol],
      startDate: java.time.LocalDate,
      endDate: java.time.LocalDate,
      fields: Seq[String],
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, FeaturePanel] =
    DDataHub.features(instruments, startDate, endDate, fields, frequency, groupedByInstrument)

  def factorValues(
      instruments: Seq[Symbol],
      startDate: java.time.LocalDate,
      endDate: java.time.LocalDate,
      factorId: String,
      lookback: Int = 20,
      frequency: Frequency = Frequency.Daily,
      groupedByInstrument: Boolean = true,
  ): Either[String, FeaturePanel] =
    DDataHub.factorValues(instruments, startDate, endDate, factorId, lookback, frequency, groupedByInstrument)
```

**注意**：bulk `instruments(start,end,market)` 与现有 `instruments(ctx)` 通过 overload 区分；无需改名。

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 9: 因子路径统一 — ExprEvalSelection / MomentumFactor / PortfolioSdkRank

**Files:**
- Modify: `crquant/src/crquant/sdk/ExprEvalSelection.scala`
- Modify: `crquant/src/crquant/selection/MomentumFactor.scala`
- Modify: `crquant/src/crquant/sdk/PortfolioSdkRank.scala`

- [ ] **Step 1: ExprEvalSelection**

```scala
  def rankExpr(...): RankResult =
    FactorCatalog.expr(exprId, lookback) match
      case Left(_) => RankResult(Vector.empty)
      case Right(expr) =>
        val ranked = ExprEval.rankCross(expr, store, symbols, asOf)
        RankResult(ranked.take(topK.max(0)).map(_._1).toVector)
```

- [ ] **Step 2: MomentumFactor 委托 FieldStore**

`MomentumFactor.score` 增加 overload 或在有 `FieldStore` 时用 `ExprEval`；最小改法 — 保持 `TimeSeries` 路径，用与 `FactorExpr.Return` 相同公式（已有 `c1/c0-1`），并加注释说明与 Catalog 一致。另增 package-private 方法供测试对比：

```scala
  def scoreFromStore(store: crquant.data.provider.FieldStore, symbol: String, asOf: Instant): Option[Double] =
    FactorCatalog.expr("momentum", lookbackDays).flatMap { expr =>
      crquant.data.expr.ExprEval.valueAt(
        crquant.data.expr.ExprEval.evalSeries(expr, store, symbol),
        asOf,
      )
    }.toOption.flatten
```

- [ ] **Step 3: PortfolioSdkRank.rankOnDay**

`rankExprOnDay` 在 `fieldStore=None` 时也走 `FactorCatalog` + feeds 路径不变；`rankOnDay` 中 `FactorId.Return` / `Momentum` 均可用 `MomentumFactor`（公式已一致）。

- [ ] **Step 4: 编译 + 现有 SDK 测试**

Run: `mill crquant.test crquant.sdk.StrategySdkR8Integration`
Expected: SUCCESS

---

### Task 10: Runner bind

**Files:**
- Modify: `crquant/src/crquant/sdk/StrategySdkRunner.scala`
- Modify: `crquant/src/crquant/selection/SelectionRunner.scala`

- [ ] **Step 1: StrategySdkRunner**

在 `hubOpt = DataHub.tryLoad(dataRoot)` 之后：

```scala
          hubOpt.foreach(DDataHub.bind)
```

- [ ] **Step 2: SelectionRunner.runSource**

在 `val hub = DataHub.load(dataRoot)` 之后：

```scala
    DDataHub.bind(hub)
```

- [ ] **Step 3: 编译**

Run: `mill crquant.compile`
Expected: SUCCESS

---

### Task 11: SdkRegistry + bigquantMap

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkRegistry.scala`
- Modify: `crquant/src/crquant/sdk/SdkTool.scala`

- [ ] **Step 1: SdkRegistry D 节点**

`apiDocJson` 中 `D` 改为含 `runtime` / `bulk` / `featureSyntax` / `factorSyntax`（见 spec §8）。

bulk methods: `tradingDays`, `instruments`, `historyData`, `features`, `factorValues`

- [ ] **Step 2: SdkTool bigquantMap 追加**

```json
"D.trading_days": "D.tradingDays(start,end,market)",
"D.instruments": "D.instruments(start,end,market)",
"D.history_data": "D.historyData(...)",
"D.features": "D.features(...)",
"D.factorValues": "D.factorValues(factorId,lookback,...)"
```

- [ ] **Step 3: ScriptTools 描述**（若有一行 summary）改为提及 D bulk。

---

### Task 12: 测试 — TestMemoryFieldStore + StrategySdkDIntegration

**Files:**
- Create: `crquant/test/src/crquant/sdk/TestMemoryFieldStore.scala`
- Create: `crquant/test/src/crquant/sdk/StrategySdkDIntegration.scala`

- [ ] **Step 1: TestMemoryFieldStore**

从 `SampleData.dailyBars` 构建内存 `FieldStore` + 简易 `CalendarIndex`（或用真实 CalendarIndex 从 bars 日期生成）：

```scala
package crquant.sdk

import crquant.data.{Bar, DataHub, SampleData, TimeSeries}
import crquant.data.provider.{CalendarIndex, FieldStore, QlibFieldStore}
import crquant.data.series.AlignedSeries
import java.time.{Instant, LocalDate, ZoneOffset}

object TestMemoryFieldStore:
  /** 2 symbol 小 hub，供 D bulk 集成测 */
  def twoSymbolHub(start: Instant, days: Int = 30): DataHub =
    // 用 package-private 或 test 可见方式构造 DataHub
    // 若 DataHub 构造器 private：在 data 包加 DataHub.forTest(cal, store)
    ???
```

**若 `DataHub` 构造 private**：在 `DataHub.scala` 追加：

```scala
  def forTest(calendar: CalendarIndex, store: FieldStore, dataRoot: Path = defaultDataRoot): DataHub =
    DataHub(DataConfig.load(dataRoot).copy(qlibRoot = dataRoot), calendar, store)
```

并实现 `MemoryFieldStore(symbols: Map[String, TimeSeries]) extends FieldStore`。

- [ ] **Step 2: StrategySdkDIntegration.scala**

```scala
package crquant.sdk

import crquant.data.SampleData
import crquant.selection.MomentumFactor
import java.time.{Instant, LocalDate, ZoneOffset}
import munit.FunSuite

class StrategySdkDIntegration extends FunSuite:

  private val start = Instant.parse("2024-06-01T00:00:00Z")
  private val startLd = LocalDate.of(2024, 6, 1)

  test("D bulk and factorValues align with M.rankExpr"):
    val hub = TestMemoryFieldStore.twoSymbolHub(start, days = 30)
    DDataHub.bind(hub)
    val syms = Seq("AAA", "BBB")
    val endLd = startLd.plusDays(29)

    val days = D.tradingDays(startLd, endLd).getOrElse(fail("tradingDays"))
    assert(days.nonEmpty)
    assert(days == days.sorted)

    val hist = D.historyData(syms, startLd, endLd, Seq("close")).getOrElse(fail("historyData"))
    assert(hist.rows.nonEmpty)

    val feat = D.features(syms, startLd, endLd, Seq("close_0", "close_1")).getOrElse(fail("features"))
    assert(feat.rows.nonEmpty)

    val asOf = start.plus(java.time.Duration.ofDays(25))
    val factorPanel = D.factorValues(syms, startLd, endLd, "momentum", 20).getOrElse(fail("factorValues"))
    val col = "momentum_20"
    val row = factorPanel.rows.find(r => r.instrument == "AAA" && r.date == asOf.atZone(ZoneOffset.UTC).toLocalDate)
    val storeScore = MomentumFactor(20).scoreFromStore(hub.store, "AAA", asOf)
    assert(row.flatMap(_.features.get(col)).zip(storeScore).forall { case (a, b) => math.abs(a - b) < 1e-9 })

    D.features(syms, startLd, endLd, Seq("foo_0")).left.foreach(e => assert(e.contains("unknown")))
    D.factorValues(syms, startLd, endLd, "bad", 20).left.foreach(e => assert(e.contains("expr") || e.contains("未注册")))

    val json = SdkRegistry.apiDocJson
    assert(json.contains("factorValues"))
    assert(json.contains("featureSyntax"))
```

- [ ] **Step 3: 全量测试**

Run: `mill crquant.test`
Expected: SUCCESS（338+ tests）

---

### Task 13: roadmap 指针（可选）

**Files:**
- Modify: `roadmap.md` — Now 段增加 D bulk 对齐条目链接 spec

---

## Spec Coverage Checklist

| Spec 要求 | Task |
|-----------|------|
| D.tradingDays | Task 5, 8 |
| D.instruments bulk | Task 5, 8 |
| D.historyData | Task 6, 8 |
| D.features lag 0..120 | Task 4, 6, 8 |
| D.factorValues | Task 7, 8 |
| FactorCatalog | Task 3, 9 |
| ExprEvalSelection 修复 | Task 9 |
| M.rank / rankExpr 统一 | Task 9 |
| MomentumFactor 对齐 | Task 9 |
| DDataHub.bind | Task 10 |
| SdkRegistry / bigquantMap | Task 11 |
| 集成测 | Task 12 |
| 保留设计（财报等）不实现 | 无 task（刻意跳过） |

---

## 易错提醒

- `CalendarIndex.dayAt` 格式为 `YYYY-MM-DD`（带连字符），与 `indexOfInstant` 一致。
- bulk `D.instruments` 扫描 `features/` 目录可能慢；测试用小 hub。
- `instruments(ctx)` 与 bulk overload 共存，编译器靠参数列表区分。
- 禁止删除 `MomentumFactor`；只增 `scoreFromStore` 或等价委托。
