# 策略目录与详情页（Strategy Catalog）

**目标**：参考 BigQuant 单策略页（概要 / 源码 / 绩效 / 深度解读），新增**策略列表 → 策略详情**；绩效来自**运行回测**产出的数据；与研究 Run 共用 Tab 组件。

**语言决策**：**全部 Scala**。crquant 无 Python 策略引擎；「源码」Tab 展示 `StrategySpec` JSON + 引擎可读说明，**不**展示 BigQuant 式 Python。

**依赖**：[2026-06-04-strategy-workshop-design.md](./2026-06-04-strategy-workshop-design.md)、[2026-06-05-strategy-research-journal-design.md](./2026-06-05-strategy-research-journal-design.md)

---

## 1. 非目标

- Python 策略代码或 BigQuant 模块链移植
- 评论 Tab、用户自建策略 CRUD
- git 内预置 demo 曲线（体积大、依赖本地 qlib）
- R1 做基准/阿尔法/贝塔、月年表后端聚合、持仓快照

---

## 2. 信息架构

```text
顶栏: 控制台 | 数据总览 | 策略 | 研究

/strategies              策略列表（内置模板卡片）
/strategies/{id}         策略详情（四 Tab）
/research                实验历史（保留）
/research/runs/{runId}   Run 详情（R2 独立路由；R1 嵌入 research.html）
```

**Tab 复用**（`strategy-detail` 组件）：

| Tab | 策略详情 | Run 详情 |
|-----|----------|----------|
| 概要 | summary + 默认 spec + KPI + 缩略曲线 | 本次 params + KPI + 曲线 |
| 源码 | StrategySpec JSON + 伪代码说明 | specSnapshot 或关联 spec |
| 绩效 | Run 切换（默认/用户）+ 曲线 + 成交表 | 固定该 run |
| 深度解读 | 内置 Markdown（只读） | 笔记 PATCH + Agent 链接 |

---

## 3. 源码 Tab 展示什么（非 Python）

BigQuant 源码 = Python `bigtrader` 回调。crquant 等价物：

```json
{
  "name": "动量 Top10",
  "selection": { "factorId": "momentum", "params": { "lookbackDays": 20 }, "topK": 10 },
  "timing": null
}
```

UI 同时渲染**可读块**（由 `StrategyCompiler` / `EngineRegistry` 生成）：

```text
选股: MomentumFactor(lookback=20) → CrossSectionRank topK=10
调仓: 每月首个交易日，次日开盘等权
费用: AShareCostConfig.Default
数据池: watchlist / csi300
```

实现语言栈：

| 层 | 语言 | 说明 |
|----|------|------|
| 策略注册 / 目录 | Scala | `StrategyCatalog` 扩展 `StrategyTemplates` |
| 回测引擎 | Scala | `PortfolioBacktest` + `PortfolioBroker` |
| HTTP API | Scala | `StrategyHandler` / `ResearchHandler` |
| 前端页面 | HTML + JS | `strategies.html`、`strategy-detail.js` |
| 默认 run 生成 | Scala CLI | `StrategyDefaultRunBootstrap` |

---

## 4. 数据模型

### 4.1 StrategyCatalogEntry

```scala
final case class StrategyCatalogEntry(
    id: String,
    title: String,
    tags: List[String],
    risk: String,
    summary: String,
    interpretation: String,   // 深度解读 Markdown
    spec: StrategySpec,
    defaultPool: String,
    defaultRunId: Option[String],
)
```

### 4.2 ResearchRun 扩展

| 字段 | 说明 |
|------|------|
| `strategyId: Option[String]` | 关联策略 id |
| `isDefault: Boolean` | 是否默认参数 run |
| `artifacts.trades` | `trades/run_{id}.json` |

### 4.3 PortfolioTrade（扩展成交）

现有 `Trade` 无 `symbol`，改为或包装为：

```scala
final case class PortfolioTrade(
    symbol: String,
    time: Instant,
    side: Side,
    size: Int,
    price: Double,
    commission: Double
)
```

`PortfolioBroker` 写 log 时必须带 symbol。

### 4.4 存储

```text
data/research/
├── strategies.json          # id → defaultRunId + summaryKpi 缓存
├── runs/run_{id}.json
├── curves/run_{id}.json
└── trades/run_{id}.json
```

---

## 5. 绩效数据来源（对齐 BigQuant）

- 绩效 Tab **不是**静态数字；来自某次 `PortfolioBacktest.run` 的结果。
- 内置策略：开发者/用户运行 `StrategyDefaultRunBootstrap` → 默认参数 run → 写入 `defaultRunId`。
- 用户点「运行回测」→ POST `/api/strategies/{id}/run` → 新 `ResearchRun`（`strategyId` 写入）。
- 提示文案：「此绩效基于默认参数运行；修改参数请运行回测。」

---

## 6. HTTP API

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/strategies` | 列表 + summaryKpi |
| GET | `/api/strategies/{id}` | 元数据 + spec + defaultRunId |
| GET | `/api/strategies/{id}/runs` | 该策略下 run 列表 |
| POST | `/api/strategies/{id}/run` | 内进程回测 → 新 run |
| GET | `/api/research/runs/{id}/trades` | 成交明细 |

POST run body 可选：`{ "pool", "topK", "lookbackDays" }`；缺省用策略 spec + defaultPool。

**必须内进程调用** `PortfolioBacktest.run`；禁止 subprocess（拿不到 curve/trades）。

---

## 7. 绩效 Tab 映射（分期）

| BigQuant | R1 (S2) | R2 (S5) |
|----------|-----------|---------|
| KPI 卡 | RunStats 5 项 | + 基准、α、β |
| 净值曲线 | equity-chart.js | + 区间缩放 |
| 成交表 | trades JSON | + 盈亏 |
| 月/年表 | — | 后端或前端聚合 |
| 持仓表 | — | rebalanceLog 推算 |

---

## 8. 与研究页关系

- **策略页**：产品视角，默认 run + 一键跑。
- **研究页**：实验视角，历史 + 2–3 run 对比；可按 `?strategy=id` 筛选。
- appendBacktest 时写入 `strategyId`；研究列表可链回 `/strategies/{id}`。

---

## 9. 分期

| 期 | 交付 |
|----|------|
| S1 | 策略列表 + 详情 Tab（概要/源码/解读静态）+ nav |
| S2 | default run bootstrap + 绩效（KPI/曲线/成交）+ PortfolioTrade |
| S3 | POST run + strategyId + 研究页筛选 |
| S4 | 研究详情 Tab 化 + `/research/runs/{id}` |
| S5 | 月年表、基准、持仓 |

---

## 10. 易错点

| 点 | 说明 |
|----|------|
| 用 Python 展示源码 | 禁止；用户会误以为可跑 Python |
| Trade 无 symbol | S2 前成交表不可用 |
| demo 曲线入 git | 禁止；本地 bootstrap |
| subprocess 回测 | 无法存档 curve/trades |
| KPI 与 run 不同步 | 更新 defaultRun 后须重写 `strategies.json` |

---

## 11. 测试

单集成测 `StrategyCatalogIntegration`：列表 API、appendBacktest(strategyId)+trades 文件、GET trades 含 symbol、按 strategyId 列 run。

---

## 12. Scala API（分层）

```text
workshop/StrategyCatalog.scala     内置策略目录 + 伪代码 + strategies.json 索引
workshop/StrategyRunner.scala      spec → PortfolioBacktest → ResearchStore
research/TradesArtifact.scala      成交 JSON 模型 + 读写
research/ResearchStore.scala       扩展 strategyId / trades / listByStrategy
ui/StrategyBackend.scala           JSON 序列化（无 HTTP）
ui/StrategyHandler.scala           /api/strategies/* 路由
ui/ResearchBackend.scala           + tradesJson、list 支持 strategy 筛选
selection/PortfolioTrade.scala     带 symbol 的成交（PortfolioBroker 使用）
```

### 12.1 领域层

```scala
// workshop/StrategyCatalog.scala
final case class SummaryKpi(
    totalReturn: Double,
    sharpeRatio: Double,
    maxDrawdown: Double
)

final case class StrategyIndexEntry(
    defaultRunId: Option[String],
    summaryKpi: Option[SummaryKpi]
)

object StrategyCatalog:
  def all: List[StrategyCatalogEntry]
  def get(id: String): Option[StrategyCatalogEntry]
  def loadIndex(dataRoot: Path): Map[String, StrategyIndexEntry]
  def saveIndex(dataRoot: Path, index: Map[String, StrategyIndexEntry]): Unit
  def linkDefaultRun(dataRoot: Path, strategyId: String, run: ResearchRun): Unit
  /** StrategyCompiler + 调仓/费用说明 → 源码 Tab 可读文本 */
  def sourceText(entry: StrategyCatalogEntry): String

// workshop/StrategyRunner.scala
final case class RunOverrides(
    pool: Option[String] = None,
    topK: Option[Int] = None,
    lookbackDays: Option[Int] = None
)

object StrategyRunner:
  /** 内进程回测；成功则 appendBacktest 并写 trades */
  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides = RunOverrides(),
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None
  ): Either[String, ResearchRun]

// research/TradesArtifact.scala
final case class TradesArtifact(
    runId: String,
    trades: Vector[PortfolioTrade],
    schemaVersion: Int = 1
)

object TradesArtifact:
  def write(dataRoot: Path, artifact: TradesArtifact): Path
  def read(dataRoot: Path, runId: String): Option[TradesArtifact]

// research/ResearchStore.scala — 新增/变更签名
def appendBacktest(
    dataRoot: Path,
    params: RunParams,
    result: PortfolioBacktestResult,
    equityTimes: Vector[Instant],
    trades: Vector[PortfolioTrade],
    strategyId: Option[String] = None,
    isDefault: Boolean = false,
    agentLink: Option[AgentLink] = None,
    projectTitle: String = ""
): ResearchRun

def listByStrategy(dataRoot: Path, strategyId: String): List[ResearchRun]
def list(dataRoot: Path, strategyId: Option[String] = None): List[ResearchRun]
```

### 12.2 UI / HTTP 层

```scala
// ui/StrategyBackend.scala — 纯 JSON，便于单测
object StrategyBackend:
  def listJson(root: Path): String
      // {"ok":true,"strategies":[{id,title,tags,risk,summaryKpi?},...]}

  def getJson(root: Path, id: String): String
      // {"ok":true,"strategy":{...},"spec":{...},"sourceText":"...","defaultRunId":"..."}

  def runsJson(root: Path, strategyId: String): String
      // {"ok":true,"runs":[ResearchRun compact,...]}

  def runJson(root: Path, strategyId: String, body: String): String
      // POST：解析 RunOverrides → StrategyRunner.runBacktest
      // 成功 {"ok":true,"runId":"...","stats":{...}}
      // 失败 {"ok":false,"error":"..."}

// ui/StrategyHandler.scala — 路由 sub path
// GET  ""           → listJson
// GET  "{id}"       → getJson
// GET  "{id}/runs"  → runsJson
// POST "{id}/run"   → runJson(body)

// ui/ResearchBackend.scala — 扩展
def tradesJson(root: Path, runId: String): String
    // {"ok":true,"trades":[{"symbol":"600519","side":"Buy",...},...]}

def listJson(root: Path, strategyId: Option[String]): String
    // 研究列表；strategyId=Some 时 filter
```

### 12.3 HTTP JSON 契约（节选）

**GET `/api/strategies`**

```json
{
  "ok": true,
  "strategies": [
    {
      "id": "momentum_top10",
      "title": "动量 Top10",
      "tags": ["趋势跟随", "选股"],
      "risk": "中",
      "summary": "20日动量横截面 Top10，月度调仓…",
      "summaryKpi": { "totalReturn": 0.32, "sharpeRatio": 1.17, "maxDrawdown": 0.115 }
    }
  ]
}
```

**GET `/api/strategies/momentum_top10`**

```json
{
  "ok": true,
  "strategy": { "id": "...", "title": "...", "interpretation": "## 适用场景\n…" },
  "spec": { "name": "...", "selection": { "factorId": "momentum", "params": { "lookbackDays": 20 }, "topK": 10 } },
  "sourceText": "选股: MomentumFactor(lookback=20) → topK=10\n调仓: …",
  "defaultRunId": "run_abc",
  "defaultPool": "watchlist"
}
```

**POST `/api/strategies/momentum_top10/run`**

```json
// request (optional)
{ "pool": "watchlist", "topK": 10, "lookbackDays": 20 }

// response
{ "ok": true, "runId": "run_xyz", "stats": { "totalReturn": 0.12, "sharpeRatio": 0.85, "maxDrawdown": 0.08, "tradeCount": 42 } }
```

**GET `/api/research/runs/run_xyz/trades`**

```json
{
  "ok": true,
  "trades": [
    { "symbol": "600519", "time": "2024-01-03T00:00:00Z", "side": "Buy", "size": 100, "price": 1680.0, "commission": 50.4 }
  ]
}
```

### 12.4 调用链（POST run）

```text
StrategyHandler
  → StrategyBackend.runJson
    → StrategyCatalog.get(id)
    → StrategyRunner.runBacktest
        → PortfolioUniverse.load(pool)
        → PortfolioBacktest.run(feeds, topK, lookback, …)
        → ResearchStore.appendBacktest(..., strategyId, trades)
        → (若 isDefault) StrategyCatalog.linkDefaultRun
  ← JSON { runId, stats }
```

**复用**：`StrategyRunner` 与 `QuantActions.runPortfolioBacktest` 共享同一回测路径；后续 refactor 可让 QuantActions 委托 `StrategyRunner`（非 R1 必须）。
