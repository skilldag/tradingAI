# 策略目录与详情页 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 新增策略列表/详情页（BigQuant 式四 Tab），Scala 后端 API + 回测绩效存档（curve/trades/run）。

**Architecture:** `StrategyCatalog`（内置模板+索引）→ `StrategyRunner`（内进程 `PortfolioBacktest`）→ `ResearchStore`（扩展 strategyId/trades）→ `StrategyBackend`/`StrategyHandler` HTTP；前端 `strategies.html` + 共享 `strategy-detail.js`。

**Tech Stack:** Scala 3.8, Mill, JDK HttpServer, circe JSON, munit 集成测

**Spec:** [docs/superpowers/specs/2026-06-05-strategy-catalog-design.md](../specs/2026-06-05-strategy-catalog-design.md)

---

## File map

| 文件 | 职责 |
|------|------|
| `workshop/StrategyCatalog.scala` | 目录条目、summary/interpretation、strategies.json、sourceText |
| `workshop/StrategyRunner.scala` | spec+overrides → 回测 → appendBacktest |
| `selection/PortfolioTrade.scala` | 带 symbol 成交 |
| `selection/PortfolioBroker.scala` | 改用 PortfolioTrade |
| `selection/PortfolioBacktestResult.scala` | trades 类型改为 PortfolioTrade |
| `research/TradesArtifact.scala` | trades JSON 读写 |
| `research/ResearchRun.scala` | +strategyId, isDefault, artifacts.trades |
| `research/ResearchJson.scala` | PortfolioTrade/TradesArtifact 编解码 |
| `research/ResearchStore.scala` | append/listByStrategy/getTrades |
| `ui/StrategyBackend.scala` | list/get/runs/run JSON |
| `ui/StrategyHandler.scala` | `/api/strategies/*` |
| `ui/ResearchBackend.scala` | +tradesJson, list 筛选 |
| `ui/ResearchHandler.scala` | +`/runs/{id}/trades`, list query |
| `ui/LocalUiServer.scala` | 注册 handler + 静态页路由 |
| `resources/ui/strategies.html` | 策略列表 |
| `resources/ui/strategy.html` | 策略详情（四 Tab） |
| `resources/ui/assets/strategy-detail.js` | Tab 组件（策略+研究复用） |
| `resources/ui/assets/nav.js` | +「策略」入口 |
| `examples/StrategyDefaultRunBootstrap.scala` | CLI 生成 default run |
| `test/.../StrategyCatalogIntegration.scala` | 单函数集成测 |

---

## Task 1: PortfolioTrade + Broker

**Files:**
- Create: `crquant/src/crquant/selection/PortfolioTrade.scala`
- Modify: `crquant/src/crquant/selection/PortfolioBroker.scala`
- Modify: `crquant/src/crquant/selection/PortfolioBacktestResult.scala`
- Modify: `crquant/test/src/crquant/selection/PortfolioBacktestSpec.scala`

- [ ] **Step 1: 新增 PortfolioTrade**

```scala
package crquant.selection

import crquant.backtest.Side
import java.time.Instant

final case class PortfolioTrade(
    symbol: String,
    time: Instant,
    side: Side,
    size: Int,
    price: Double,
    commission: Double
)
```

- [ ] **Step 2: PortfolioBroker 成交 log 带 symbol**

`private val tradeLog = Vector.newBuilder[PortfolioTrade]`；`fillBuy`/`fillSell` 写入 `PortfolioTrade(sym, ...)`。

- [ ] **Step 3: PortfolioBacktestResult.trades 改为 Vector[PortfolioTrade]**

- [ ] **Step 4: 跑现有测试**

Run: `mill crquant.test`  
Expected: `PortfolioBacktestSpec` PASS（若有 Trade 引用处一并改）

---

## Task 2: ResearchRun 扩展 + TradesArtifact

**Files:**
- Create: `crquant/src/crquant/research/TradesArtifact.scala`
- Modify: `crquant/src/crquant/research/ResearchRun.scala`
- Modify: `crquant/src/crquant/research/ResearchJson.scala`
- Modify: `crquant/src/crquant/research/ResearchStore.scala`
- Modify: `crquant/test/src/crquant/research/ResearchStoreIntegration.scala`

- [ ] **Step 1: ResearchRun 加字段**

```scala
// ResearchRun 新增
strategyId: Option[String] = None,
isDefault: Boolean = false,

// RunArtifacts 新增
trades: Option[String] = None   // 相对路径 trades/run_{id}.json
```

旧 JSON 缺字段时 circe 用 default。

- [ ] **Step 2: TradesArtifact**

```scala
object TradesArtifact:
  def tradesPath(dataRoot: Path, runId: String): Path =
    ResearchStore.researchRoot(dataRoot).resolve(s"trades/$runId.json")

  def write(dataRoot: Path, artifact: TradesArtifact): Unit = ...
  def read(dataRoot: Path, runId: String): Option[TradesArtifact] = ...
```

- [ ] **Step 3: appendBacktest 写 trades 文件**

签名见 spec §12.1；`trades` 参数 `Vector[PortfolioTrade]`；`RunArtifacts.trades = Some(s"trades/$id.json")`。

- [ ] **Step 4: listByStrategy + getTrades**

```scala
def listByStrategy(dataRoot: Path, strategyId: String): List[ResearchRun] =
  list(dataRoot).filter(_.strategyId.contains(strategyId))

def getTrades(dataRoot: Path, runId: String): Option[TradesArtifact] =
  TradesArtifact.read(dataRoot, runId)
```

- [ ] **Step 5: 更新 ResearchStoreIntegration**

append 时传 `trades = Vector(PortfolioTrade("600519", ...))`；断言 `getTrades` 含 symbol。

Run: `mill crquant.test`

---

## Task 3: StrategyCatalog

**Files:**
- Create: `crquant/src/crquant/workshop/StrategyCatalog.scala`
- Modify: `crquant/src/crquant/workshop/StrategyTemplates.scala`（可选：Template 加 summary 字段或 Catalog 内定义）

- [ ] **Step 1: 模型 + 内置条目**

```scala
object StrategyCatalog:
  val entries: List[StrategyCatalogEntry] = List(
    StrategyCatalogEntry(
      id = "momentum_top10",
      title = "动量 Top10",
      tags = List("趋势跟随", "选股"),
      risk = "中",
      summary = "20日价格动量横截面排名，每月首个交易日调仓，等权持有 Top10。",
      interpretation = "## 逻辑\n动量因子…\n\n## 风险\n…",
      spec = StrategyTemplates.all.find(_.id == "momentum_top10").get.spec,
      defaultPool = "watchlist",
      defaultRunId = None,
    ),
    // momentum_sma 同理
  )

  def get(id: String): Option[StrategyCatalogEntry] =
    entries.find(_.id == id)

  def sourceText(entry: StrategyCatalogEntry): String =
    val compiled = StrategyCompiler.compile(entry.spec, PoolSnapshot(Nil)) // 或专用 snapshot
    s"""选股: ${compiled.blocks.headOption.map(_.message).getOrElse("—")}
       |${entry.spec.timing.map(t => s"择时: ${t.strategyId}").getOrElse("择时: 无")}
       |调仓: 每月首个交易日，次日开盘等权
       |费用: AShareCostConfig.Default
       |默认池: ${entry.defaultPool}""".stripMargin
```

- [ ] **Step 2: strategies.json 索引**

```scala
def indexPath(dataRoot: Path): Path =
  ResearchStore.researchRoot(dataRoot).resolve("strategies.json")

def loadIndex(dataRoot: Path): Map[String, StrategyIndexEntry] = ...
def linkDefaultRun(dataRoot: Path, strategyId: String, run: ResearchRun): Unit = ...
```

`linkDefaultRun`：更新 index 中 `defaultRunId` + `summaryKpi`（从 run.stats）。

---

## Task 4: StrategyRunner

**Files:**
- Create: `crquant/src/crquant/workshop/StrategyRunner.scala`

- [ ] **Step 1: 实现 runBacktest**

```scala
object StrategyRunner:
  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, ResearchRun] =
    try
      val sel   = entry.spec.selection.getOrElse(return Left("策略无选股块"))
      val pool  = overrides.pool.getOrElse(entry.defaultPool)
      val topK  = overrides.topK.getOrElse(sel.topK)
      val lb    = overrides.lookbackDays.getOrElse(sel.params.getOrElse("lookbackDays", 20))
      val wl    = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val source = PoolSource.fromString(pool, wl)
      val loaded = PortfolioUniverse.load(source, dataRoot)
      if loaded.feeds.size < 2 then return Left(s"need >= 2 symbols, got ${loaded.feeds.size}")
      val cost = AShareCostConfig.loadFromMeta(dataRoot)
      val res  = PortfolioBacktest.run(loaded.feeds, topK, lb, cost = cost, universeOn = loaded.universeOn)
      val params = RunParams(loaded.label, topK, lb, sel.factorId)
      val run = ResearchStore.appendBacktest(
        dataRoot, params, res, res.equityTimes, res.trades,
        strategyId = Some(strategyId), isDefault = isDefault, agentLink = agentLink,
        projectTitle = entry.title,
      )
      if isDefault then StrategyCatalog.linkDefaultRun(dataRoot, strategyId, run)
      Right(run)
    catch case e: Exception => Left(e.getMessage)
```

- [ ] **Step 2: 手动验证（有 qlib 数据时）**

Run: `mill crquant.runMain examples.StrategyDefaultRunBootstrap`（Task 8 创建后）

---

## Task 5: StrategyBackend + StrategyHandler

**Files:**
- Create: `crquant/src/crquant/ui/StrategyBackend.scala`
- Create: `crquant/src/crquant/ui/StrategyHandler.scala`
- Modify: `crquant/src/crquant/ui/LocalUiServer.scala`

- [ ] **Step 1: StrategyBackend**

```scala
object StrategyBackend:
  def listJson(root: Path): String
  def getJson(root: Path, id: String): String
  def runsJson(root: Path, strategyId: String): String
  def runJson(root: Path, strategyId: String, body: String): String
```

`runJson` 解析 body：`pool`/`topK`/`lookbackDays` 可选；调 `StrategyRunner.runBacktest`；带 `ResearchBackend.currentAgentLink`。

- [ ] **Step 2: StrategyHandler 路由**

```scala
final class StrategyHandler(root: Path) extends HttpHandler:
  // GET  ""              → listJson
  // GET  "{id}"          → getJson
  // GET  "{id}/runs"     → runsJson
  // POST "{id}/run"      → runJson(body)
```

- [ ] **Step 3: LocalUiServer 注册**

```scala
server.createContext("/api/strategies", new StrategyHandler(root))
// pages:
"/strategies"      -> "/ui/strategies.html"
"/strategies.html" -> "/ui/strategies.html"
"/strategy"        -> "/ui/strategy.html"   // ?id=momentum_top10
```

---

## Task 6: Research API 扩展

**Files:**
- Modify: `crquant/src/crquant/ui/ResearchBackend.scala`
- Modify: `crquant/src/crquant/ui/ResearchHandler.scala`

- [ ] **Step 1: tradesJson**

```scala
def tradesJson(root: Path, id: String): String =
  ResearchStore.getTrades(root.resolve("data"), id) match
    case None    => s"""{"ok":false,"error":"no trades for ${UiJson.esc(id)}"}"""
    case Some(a) => s"""{"ok":true,"trades":${ResearchJson.tradesCompact(a.trades)}}"""
```

- [ ] **Step 2: ResearchHandler 加路由**

```scala
case s"runs/$id/trades" if method == "GET" =>
  ResearchBackend.tradesJson(root, id)
```

- [ ] **Step 3: list 支持 strategyId query**

`GET /api/research/runs?strategy=momentum_top10` → filter list。

---

## Task 7: 前端 S1（列表 + 详情 Tab 静态）

**Files:**
- Create: `crquant/resources/ui/strategies.html`
- Create: `crquant/resources/ui/strategy.html`
- Create: `crquant/resources/ui/assets/strategy-detail.js`
- Modify: `crquant/resources/ui/assets/nav.js`

- [ ] **Step 1: nav 加「策略」** → `/strategies`

- [ ] **Step 2: strategies.html**

fetch `GET /api/strategies` → 卡片 grid（title, tags, risk, summaryKpi）→ 链接 `/strategy?id={id}`

- [ ] **Step 3: strategy.html + strategy-detail.js**

四 Tab：概要（summary+spec 参数）、源码（spec JSON + sourceText pre）、绩效（placeholder）、深度解读（interpretation markdown 纯文本即可）。

- [ ] **Step 4: 浏览器验证**

Run: `make run` → 打开 `http://127.0.0.1:8765/strategies`

---

## Task 8: 前端 S2 + Bootstrap（绩效 Tab）

**Files:**
- Modify: `crquant/resources/ui/strategy.html`
- Modify: `crquant/resources/ui/assets/strategy-detail.js`
- Create: `crquant/src/examples/StrategyDefaultRunBootstrap.scala`

- [ ] **Step 1: 绩效 Tab 逻辑**

- 读 `defaultRunId`；GET curve + stats + trades
- Run 切换下拉：GET `/api/strategies/{id}/runs`
- 「运行回测」→ POST run → 刷新

- [ ] **Step 2: Bootstrap CLI**

```scala
@main def strategyDefaultRunBootstrap(): Unit =
  val root = Paths.get(sys.props.getOrElse("user.dir", "."))
  StrategyCatalog.entries.foreach { e =>
    StrategyRunner.runBacktest(root, e, RunOverrides(), e.id, isDefault = true) match
      case Left(msg)  => println(s"${e.id}: SKIP $msg")
      case Right(run) => println(s"${e.id}: default run ${run.id}")
  }
```

- [ ] **Step 3: 有 qlib 时跑 bootstrap，刷新策略页绩效**

---

## Task 9: 集成测 StrategyCatalogIntegration

**Files:**
- Create: `crquant/test/src/crquant/workshop/StrategyCatalogIntegration.scala`

- [ ] **Step 1: 单函数集成测**

```scala
class StrategyCatalogIntegration extends FunSuite:
  test("catalog list get runs trades and strategy filter"):
    assert(StrategyCatalog.get("momentum_top10").isDefined)
    val dataRoot = Files.createTempDirectory("crq-catalog")
    // mock appendBacktest with strategyId + PortfolioTrade
    // assert listByStrategy, getTrades, index linkDefaultRun
```

Run: `mill crquant.test`

---

## Task 10: 研究页 S3/S4（可选后续）

- [ ] research.html 详情区接入 `strategy-detail.js`
- [ ] 列表列 `strategyId` + 筛选 `?strategy=`
- [ ] `/research/runs/{id}` 独立路由（R2）

---

## Spec self-review

| Spec 节 | 对应 Task |
|---------|-----------|
| §2 信息架构 | Task 7, 10 |
| §12 Scala API | Task 1–6 |
| §5 绩效来源 | Task 4, 8 |
| §6 HTTP | Task 5, 6 |
| §11 测试 | Task 9 |

无 TBD；类型名 `PortfolioTrade`/`StrategyRunner`/`StrategyCatalog` 全文一致。
