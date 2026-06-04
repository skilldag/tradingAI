# A 股贴近实盘数据层 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 统一 CSV + manifest 数据目录，回测默认读前复权(qfq)，`AShareBroker` 实现 T+1/印花税/100股，`DataCatalog` 为唯一路径入口。

**Architecture:** `Fetcher → CsvBarStore → manifest → DataCatalog.load → DataQuality → Cerebro(AShareBroker)`。123 积分：`raw` 用 Tushare `daily`，`qfq` 用东财脚本或手工 CSV；2000+ 分后接 `pro_bar` 同路径。

**Tech Stack:** Scala 3.8.3, Mill 1.1.2, munit, java.net.http (Tushare), 现有 `DataLoader`/`TimeSeries`

**Spec:** [docs/superpowers/specs/2026-06-04-quant-data-near-live-design.md](../specs/2026-06-04-quant-data-near-live-design.md)

---

## Task 1: AdjustKind + CsvBarStore

**Files:**
- Create: `crquant/src/crquant/data/AdjustKind.scala`
- Create: `crquant/src/crquant/data/store/CsvBarStore.scala`
- Modify: `.gitignore`（确认 `data/` 已忽略）

- [ ] **Step 1: AdjustKind**

```scala
package crquant.data

enum AdjustKind:
  case Raw, Qfq, Hfq
  def dirName: String = this match
    case Raw => "raw"
    case Qfq => "qfq"
    case Hfq => "hfq"
```

- [ ] **Step 2: CsvBarStore**

```scala
package crquant.data.store

import crquant.data.{AdjustKind, DataLoader, TimeSeries}
import java.nio.file.{Files, Path, StandardCopyOption}

object CsvBarStore:
  def pathFor(dataRoot: Path, symbol: String, adjust: AdjustKind): Path =
    dataRoot.resolve(s"daily/${adjust.dirName}/$symbol.csv")

  def write(series: TimeSeries, path: Path): Unit =
    val parent = path.getParent
    if parent != null then Files.createDirectories(parent)
    val tmp = path.resolveSibling(s"${path.getFileName}.tmp")
    try
      DataLoader.writeCsv(tmp, series)
      Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    catch
      case e: Exception =>
        try Files.deleteIfExists(tmp)
        catch case _: Exception => ()
        throw e

  def read(symbol: String, path: Path): TimeSeries =
    DataLoader.loadCsv(symbol, path)
```

- [ ] **Step 3:** `mill crquant.compile` 成功

---

## Task 2: DataCatalog + manifest

**Files:**
- Create: `crquant/src/crquant/data/DataCatalog.scala`
- Create: `data/meta/costs.json`（模板，本地）
- Test: `crquant/test/src/crquant/data/DataCatalogSpec.scala`

- [ ] **Step 1: 失败测试（单函数）**

```scala
package crquant.data

import munit.FunSuite
import java.nio.file.Files

class DataCatalogSpec extends FunSuite:
  test("upsert and resolve manifest entry"):
    val dir = Files.createTempDirectory("catalog")
    val cat = DataCatalog.empty(dir)
    cat.upsert(DataCatalog.Entry(
      symbol = "000001", tsCode = "000001.SZ", adjust = AdjustKind.Raw,
      source = "tushare_daily", path = "daily/raw/000001.csv",
      start = "20200101", end = "20241231", bars = 10, volUnit = "share"
    ))
    cat.save()
    val loaded = DataCatalog.load(dir)
    val e = loaded.resolveEntry("000001", AdjustKind.Raw).get
    assertEquals(e.path, "daily/raw/000001.csv")
```

- [ ] **Step 2: 实现 `DataCatalog`**

核心 API：

```scala
final case class Entry(symbol, tsCode, adjust, source, path, start, end, bars, volUnit, fetchedAt)
object DataCatalog:
  def load(root: Path = defaultDataRoot): DataCatalog
  def empty(root: Path): DataCatalog
  def upsert(e: Entry): Unit
  def save(): Unit
  def resolvePath(symbol: String, adjust: AdjustKind): Path
  def resolveEntry(symbol: String, adjust: AdjustKind): Option[Entry]
  def loadSeries(symbol: String, adjust: AdjustKind): TimeSeries
```

manifest JSON：`{ "schema_version": 1, "entries": [ ... ] }`，手写 JSON 拼接（零依赖），`fetchedAt` 用 `Instant.now`.

- [ ] **Step 3:** `mill crquant.test` → `DataCatalogSpec` 通过

---

## Task 3: TradeCalendar

**Files:**
- Create: `crquant/src/crquant/data/TradeCalendar.scala`
- Create: `data/calendar/sse_trade_dates.csv`（示例：从现有 000001 raw/qfq 的 date 列提取或手工 2024 若干行）
- Test: `crquant/test/src/crquant/data/TradeCalendarSpec.scala`

- [ ] **Step 1: 测试**

```scala
test("filter bars to trade dates only"):
  val cal = TradeCalendar.fromCsv("20240102\n20240103\n20240104")
  val bars = Vector(/* 含 20240103 周末空洞 */)
  val filtered = cal.alignBars(bars)
  assert(filtered.forall(b => cal.isTradeDate(b.time)))
```

- [ ] **Step 2: 实现**

- `fromCsv(String)` / `fromPath(Path)`
- `isTradeDate(Instant): Boolean`（按 UTC 日键 yyyyMMdd）
- `alignBars(Vector[Bar]): Vector[Bar]`

- [ ] **Step 3:** `mill crquant.test` 通过

---

## Task 4: DataQuality

**Files:**
- Create: `crquant/src/crquant/data/quality/DataQuality.scala`
- Test: `crquant/test/src/crquant/data/quality/DataQualitySpec.scala`

- [ ] **Step 1: 测试非法 OHLC**

```scala
test("reject invalid ohlc"):
  val bad = TimeSeries("T", Vector(Bar(t0, 10, 9, 11, 10, 100))) // high < open
  intercept[IllegalArgumentException](DataQuality.check(bad))
```

- [ ] **Step 2: 实现 `check(series: TimeSeries): Unit`**

- 非空、已排序（或 sort 后比对）
- `low <= open,close <= high`
- `volume >= 0`

- [ ] **Step 3:** `mill crquant.test` 通过

---

## Task 5: AShareCostConfig + AShareBroker

**Files:**
- Create: `crquant/src/crquant/data/AShareCostConfig.scala`
- Create: `data/meta/costs.json`
- Create: `crquant/src/crquant/backtest/AShareBroker.scala`
- Test: `crquant/test/src/crquant/backtest/AShareBrokerSpec.scala`

- [ ] **Step 1: costs.json 模板**

```json
{
  "commission_rate": 0.0003,
  "stamp_tax_rate": 0.0005,
  "lot_size": 100,
  "slippage_bps": 0
}
```

- [ ] **Step 2: AShareBrokerSpec（单函数集成）**

```scala
test("t1 block same day sell and stamp tax on sell"):
  val cfg = AShareCostConfig.Default
  val broker = AShareBroker(100_000, cfg)
  val t0 = Instant.parse("2024-01-02T00:00:00Z")
  val t1 = Instant.parse("2024-01-03T00:00:00Z")
  val b0 = Bar(t0, 10,10,10,10, 1000)
  val b1 = Bar(t1, 10,10,10,10, 1000)
  broker.buy(100)
  broker.fillAtOpen(b0)          // 成交买
  broker.sell(100)
  broker.fillAtOpen(b0)          // 同日卖应不成交或部分
  assertEquals(broker.position, 100)
  broker.fillAtOpen(b1)          // 次日卖
  assert(broker.position < 100)
  val sellTrade = broker.trades.find(_.side == Side.Sell).get
  assert(sellTrade.commission > 0) // 含佣金+印花税
```

- [ ] **Step 3: 实现 AShareBroker**

- 复制 `Broker` 结构，增加：
  - `lotSize` 向下取整：`effectiveSize = (size / lotSize) * lotSize`
  - `boughtTodayQty`：换日（`epochDay` 变）清零；`fillSell` 最多卖 `position - boughtTodayQty`
  - `fillBuy` 成功后 `boughtTodayQty += qty`
  - `fillSell`：`comm = proceeds * commissionRate + proceeds * stampTaxRate`

- [ ] **Step 4:** `mill crquant.test` 通过

---

## Task 6: Cerebro 接入 AShareBroker

**Files:**
- Modify: `crquant/src/crquant/backtest/Cerebro.scala`
- Modify: `crquant/test/src/crquant/backtest/Phase3BacktestSpec.scala`（可选保留 commissionRate=0 用 Broker）

- [ ] **Step 1: 增加重载**

```scala
def run(
    data: TimeSeries,
    strategy: Strategy,
    initialCash: Double = 100_000.0,
    cost: AShareCostConfig = AShareCostConfig.Default,
    useAShareRules: Boolean = false
): BacktestResult =
  val broker =
    if useAShareRules then AShareBroker(initialCash, cost)
    else Broker(initialCash, cost.commissionRate)
  // 其余不变
```

为保持兼容，`AShareCostConfig` 含 `commissionRate` 字段。

- [ ] **Step 2:** `mill crquant.test` 全绿

---

## Task 7: TushareFetcher + RateLimiter + Fetch 示例

**Files:**
- Create: `crquant/src/crquant/data/tushare/RateLimiter.scala`
- Modify: `crquant/src/crquant/data/tushare/TushareFetcher.scala`
- Modify: `crquant/src/examples/FetchTushareCsv.scala`
- Modify: `scripts/fetch_daily_curl.py`（写入 `daily/qfq/`，可选写 manifest 侧车 json）

- [ ] **Step 1: RateLimiter**

```scala
object RateLimiter:
  private val MinIntervalMs = 1200L // ~50/min
  private var lastAt = 0L
  def acquire(): Unit = synchronized { ... Thread.sleep(...) }
```

在 `TushareClient.query` 前调用 `acquire()`.

- [ ] **Step 2: TushareFetcher 改路径**

```scala
def defaultCachePath(symbol: String, adjust: AdjustKind = AdjustKind.Raw): Path =
  CsvBarStore.pathFor(DataLoader.defaultDataDir, symbol, adjust)

def fetchDaily(..., catalog: Option[DataCatalog] = None): TimeSeries =
  RateLimiter.acquire()
  // ... fetch ...
  val path = defaultCachePath(symbol, AdjustKind.Raw)
  CsvBarStore.write(series, path)
  val cat = catalog.getOrElse(DataCatalog.load())
  cat.upsert(Entry(..., adjust = AdjustKind.Raw, source = "tushare_daily", ...))
  cat.save()
  series
```

- [ ] **Step 3: FetchTushareCsv** 打印 manifest 路径

- [ ] **Step 4: fetch_daily_curl.py** 输出改为 `data/daily/qfq/{symbol}.csv`（与 CsvBarStore 一致）

- [ ] **Step 5:** 手工验证（需 token/网络）

```bash
export TUSHARE_TOKEN=...
mill crquant.runMain examples.FetchTushareCsv 000001 20200101 20241231
ls data/daily/raw/000001.csv data/manifest.json
```

---

## Task 8: MyCsvBacktest + 迁移脚本

**Files:**
- Modify: `crquant/src/examples/MyCsvBacktest.scala`
- Create: `scripts/migrate-data-layout.sh`
- Modify: `README.md`, `docs/D-crquant-current.md`

- [ ] **Step 1: migrate-data-layout.sh**

```bash
#!/usr/bin/env bash
mkdir -p data/daily/raw data/daily/qfq data/calendar data/meta data/universe
[ -f data/000001_daily.csv ] && mv data/000001_daily.csv data/daily/raw/000001.csv
```

- [ ] **Step 2: MyCsvBacktest**

```scala
val cat = DataCatalog.load()
val adjust = AdjustKind.Qfq
val path = cat.resolvePath(symbol, adjust) // 不存在时清晰报错+提示 fetch-daily-curl
val data = DataQuality.check(cat.loadSeries(symbol, adjust))
Cerebro.run(data, SmaCross(...), useAShareRules = true)
```

- [ ] **Step 3: README** 补充 qfq/raw、manifest、123分过渡

- [ ] **Step 4:** 迁移后 `mill crquant.runMain examples.MyCsvBacktest 000001`（需先有 qfq 文件）

---

## Task 9: TushareProBarFetcher（stub + 积分检测）

**Files:**
- Create: `crquant/src/crquant/data/tushare/TushareProBarFetcher.scala`
- Create: `crquant/src/examples/FetchTushareQfq.scala`

- [ ] **Step 1:** 调用 `pro_bar` API（同 TushareClient.query，`api_name=pro_bar`，params 含 `adj=qfq`），解析 fields 同 daily，写入 `AdjustKind.Qfq`，更新 manifest `source=tushare_pro_bar`

- [ ] **Step 2:** 若 API 返回积分错误，抛出 `TushareException` 提示 2000+ 或改用 `./scripts/fetch-daily-curl.sh`

- [ ] **Step 3:** 不加入 CI 外网测试；文档说明

---

## Task 10: 文档合并

**Files:**
- Modify: `docs/D-8-quant-data-design.md` → 顶部链接新 spec
- Create: `T-9-quant-data-near-live.md`（任务 checklist，指向本 plan）

---

## Spec 覆盖自检

| Spec § | Task |
|--------|------|
| 目录 manifest | 1–2, 8 |
| 123分过渡 qfq | 7–8, 9 |
| AShare 成本 T+1 lot | 5–6 |
| TradeCalendar | 3 |
| DataQuality | 4 |
| 增量更新 | **未在本计划** → P1 follow-up |
| 涨跌停停牌 | **P1 follow-up** |
| loadMany/Parallel | **P2 follow-up** |
| data/ gitignore | 已存在 |
| 验收标准 | Task 2,5,4,3,8 |

---

## 执行选项

**Plan 已保存:** `docs/superpowers/plans/2026-06-04-quant-data-near-live.md`

1. **Subagent-Driven（推荐）** — 每 Task 独立子代理 + 审查  
2. **Inline Execution** — 本会话按 Task 顺序实现，检查点批处理  

回复 **1** 或 **2** 开始写代码。
