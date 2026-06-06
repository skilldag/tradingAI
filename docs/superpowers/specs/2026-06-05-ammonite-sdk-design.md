# 策略 SDK + Ammonite 脚本（取代 CrQ）

**目标**：策略源码为 **真实 Scala**（`.sc`），经 **Ammonite** 加载；平台能力通过 **`crquant.sdk.*`** 暴露（Scala idiomatic 风格 B）。R1 覆盖组合回测主路径，对齐 BigQuant BigTrader 核心能力 subset。

**取代**：[2026-06-05-strategy-script-design.md](./2026-06-05-strategy-script-design.md)（CrQ 为过渡实现，R1 SDK 落地后 **deprecated**）。

**依赖**：`PortfolioBroker`、`MomentumFactor`、`EngineRegistry` 能力、`StrategySourceStore` 存储路径、ResearchStore `scriptHash`。

---

## 1. 核心决策

| 决策 | 说明 |
|------|------|
| 脚本格式 | `.sc`，标准 Scala + `crquant.sdk` import |
| 执行 | `StrategySdkRunner`：Ammonite 编译/加载 `StrategyLifecycle` → 事件循环 |
| API 风格 | **R8 — M/D/T Facade**（`D.*` / `M.*` / `T.*`）；见 [mdt-namespace-design.md](./2026-06-06-mdt-namespace-design.md) |
| 真相源 | `data/strategies/{id}.sc`；内置 seed `resources/strategies/{id}.sc` |
| 安全 R1 | Ammonite 预置 import 白名单；禁止 `os.*` / 任意文件 IO；脚本仅调用 `sdk` 包 |
| 撮合模型 | 与 BigQuant 一致：当日 `handleBar` 下单 → **下一交易日开盘** 撮合（现有 `PortfolioBroker`） |

> **R8 更新（2026-06-06）**：脚本对外 API 改为 M/D/T Facade，见 [mdt-namespace-design.md](./2026-06-06-mdt-namespace-design.md)。`ctx.trade.*` 不再作为脚本公开 API。

---

## 2. 非目标（R1）

- `orderTargetPercent` 等细粒度单票下单（R2）
- `handleOrder` / `handleTrade` 委托回报回调（R2）
- `userStore` 跨 run 持久化（R2）
- 期货 / 期权 / L2 / `dai.query` 批量因子
- 单票 `Cerebro` 模式（独立 spec）
- CrQ 新功能开发（仅只读兼容至迁移完成）

---

## 3. BigQuant 对照（R1 覆盖 subset）

| BigQuant | crquant.sdk (B) | R1 |
|----------|-----------------|-----|
| `initialize(context)` | `initialize(ctx: StrategyContext)` | ✅ |
| `before_trading_start` | `beforeTrading(ctx, data)` | ✅ |
| `handle_data` | `handleBar(ctx, data)` | ✅ |
| `after_trading` | `afterTrading(ctx, data)` | ✅ stub |
| `context.get_trading_day()` | `ctx.calendar.tradingDay` | ✅ |
| `context.trading_day_index` | `ctx.calendar.tradingDayIndex` | ✅ |
| `get_prev/next_trading_day` | `calendar.prev/nextTradingDay` | ✅ |
| 调仓日判断 | `ctx.calendar.isRebalanceDay` | ✅ |
| `data.current(sym, field)` | `data.current(symbol, field)` | ✅ |
| `data.history(sym, field, n, freq)` | `data.history(...)` | ✅ |
| `data.current_dt` | `data.currentTime` | ✅ |
| `context.get_balance()` 等 | `ctx.account.totalValue/cash/positions` | ✅ 只读 |
| `context.order_target_percent` | `ctx.trade.orderTargetPercent` | ❌ R2 |
| `handle_data_weight_based` | `ctx.trade.rebalanceEqualWeight` | ✅ |
| 因子横截面 rank | `ctx.selection.rank(factorId, lookback)` | ✅ |
| `context.user_store` | `ctx.userStore` | ✅ 内存 |
| `context.set_commission` | `ctx.config.commission` | ✅ initialize 内 |
| `bigtrader.run(...)` | `StrategyHost.run(config, lifecycle)` | ✅ 内部 |

---

## 4. SDK 契约（`crquant.sdk`）

### 4.1 生命周期

```scala
trait StrategyLifecycle:
  def initialize(ctx: StrategyContext): Unit = ()
  def beforeTrading(ctx: StrategyContext, data: BarData): Unit = ()
  def handleBar(ctx: StrategyContext, data: BarData): Unit
  def afterTrading(ctx: StrategyContext, data: BarData): Unit = ()
```

Ammonite 脚本 **object 或顶层 def** 实现上述四者；`StrategyHost` 通过反射/命名约定加载（见 §6）。

### 4.2 StrategyContext

```scala
final class StrategyContext private (...):
  def instruments: Seq[Symbol]
  def params: StrategyParams      // pool, topK, lookback, rebalance
  def config: RunConfig           // initialCash, commission
  def calendar: CalendarApi
  def account: AccountApi
  def trade: TradeApi
  def selection: SelectionApi
  def userStore: mutable.Map[String, Any]
  def runMode: RunMode            // Backtest only in R1
  def log: Logger
```

**StrategyParams**（initialize 可写，与 CrQ ctx 字段对齐）：

| 字段 | 默认 | 说明 |
|------|------|------|
| `pool` | `"watchlist"` | `PoolSource` id |
| `topK` | `10` | 持仓数 |
| `lookback` | `20` | 因子回看 |
| `rebalance` | `"monthly_first"` | R1 仅此项 |

### 4.3 CalendarApi

```scala
trait CalendarApi:
  def tradingDay: java.time.LocalDate
  def tradingDayIndex: Int
  def isRebalanceDay: Boolean
  def prevTradingDay(from: LocalDate = tradingDay): LocalDate
  def nextTradingDay(from: LocalDate = tradingDay): LocalDate
```

### 4.4 BarData

```scala
enum BarField: Open, High, Low, Close, Volume
enum Frequency: Daily  // R1 仅 Daily

trait BarData:
  def current(symbol: Symbol, field: BarField): Option[Double]
  def history(symbol: Symbol, field: BarField, count: Int, freq: Frequency = Frequency.Daily): Vector[Double]
  def currentTime: Instant
```

### 4.5 AccountApi（只读）

```scala
final case class Position(symbol: Symbol, qty: Int, avgCost: Double, marketValue: Double)

trait AccountApi:
  def cash: Double
  def totalValue: Double
  def positions: Map[Symbol, Position]
  def position(symbol: Symbol): Option[Position]
```

### 4.6 TradeApi（R1）

```scala
trait TradeApi:
  /** 下一开盘等权调仓至 symbols；不在列表中的持仓清零 */
  def rebalanceEqualWeight(symbols: Seq[Symbol]): Unit
  // R2: order, orderTarget, orderTargetPercent, ...
```

内部：`scheduleRebalance` + 现有 `PortfolioBroker.executeRebalance`（与 CrQ `rebalance_equal_weight` 相同语义）。

### 4.7 SelectionApi

```scala
final class RankResult private (symbols: Vector[Symbol]):
  def top(k: Int): Seq[Symbol]

trait SelectionApi:
  def rank(factorId: FactorId, lookback: Int): RankResult
```

R1 因子：`FactorId.Momentum`（`"momentum"`），实现委托 `EngineRegistry.buildFactor`。

### 4.8 SdkRegistry

```scala
object SdkRegistry:
  def capabilitiesJson: String   // 继承 EngineRegistry.capabilitiesJson 并追加 sdk lifecycle / BarField
  def apiDocJson: String         // Agent 用：方法签名 + 示例 .sc
```

### 4.9 RunConfig / StrategyHost

```scala
final case class BacktestConfig(
    root: Path,
    strategyId: String,
    startDate: Option[LocalDate] = None,
    endDate: Option[LocalDate] = None,
    overrides: RunOverrides = RunOverrides.empty,
)

object StrategyHost:
  def run(config: BacktestConfig, lifecycle: StrategyLifecycle): Either[String, ResearchRun]
```

---

## 5. 架构

```text
UI strategy.html（源码 Tab，.sc 扩展名）
  GET/PUT /api/strategies/{id}/source
        ↓
StrategySourceStore
  resources/strategies/{id}.sc    内置模板
  data/strategies/{id}.sc         用户副本
        ↓
StrategySdkRunner
  AmmoniteSession.compile(source)
  → StrategyLifecycle 实例
  → PortfolioStrategyContext（实现 StrategyContext，替代 script.PortfolioContext）
  → 事件循环（复用 StrategyScriptRunner.execute 逻辑）
        ↓
ResearchStore.appendBacktest(..., scriptHash)
```

**与 CrQ 模块关系**

| 现有 | R1 变化 |
|------|---------|
| `StrategyScriptRunner` | 保留；`StrategySdkRunner` 并行，UI 优先 `.sc` |
| `script.PortfolioContext` | 逻辑迁入 `sdk.PortfolioStrategyContext` |
| `CrqParser/Validator/Interpreter` | 冻结，不删；无 `.sc` 时 fallback `.crq` |
| `ScriptApiRegistry` | 演进为 `SdkRegistry.apiDocJson` |
| `ScriptTools` | 改读 `SdkRegistry`，生成 `.sc` 模板 |

---

## 6. Ammonite 宿主（要点）

**依赖**：mill 模块 `crquant` 增加 `com.lihaoyi::ammonite`（版本与 Scala 3 对齐）。

**加载约定**（易错）：

1. 脚本必须 `import crquant.sdk._`
2. 四生命周期为 **顶层 `def`**（与 CrQ 同名语义，Scala 命名）：
   - `def initialize(ctx: StrategyContext): Unit`
   - `def beforeTrading(ctx: StrategyContext, data: BarData): Unit`
   - `def handleBar(ctx: StrategyContext, data: BarData): Unit`
   - `def afterTrading(ctx: StrategyContext, data: BarData): Unit`
3. Ammonite `interp` 限制：`predef` 注入 `StrategyContext` 等类型；**不**暴露 `java.io.File` / `os.Path`
4. 编译失败 → `Left` 错误信息含 Ammonite 行号；**不可 run**
5. `StrategySdkRunner` 与 `StrategyScriptRunner` **共用** `execute()` 私有逻辑（抽 `PortfolioBacktestLoop`）

**Agent 示例模板**（写入 `resources/strategies/momentum_top10.sc`）：

```scala
import crquant.sdk._

def initialize(ctx: StrategyContext): Unit =
  ctx.params.pool = "watchlist"
  ctx.params.topK = 10
  ctx.params.lookback = 20
  ctx.params.rebalance = "monthly_first"
  ctx.config.commission = Commission.aShareDefault

def handleBar(ctx: StrategyContext, data: BarData): Unit =
  if !ctx.calendar.isRebalanceDay then return
  val ranked = ctx.selection.rank(FactorId.Momentum, ctx.params.lookback)
  ctx.trade.rebalanceEqualWeight(ranked.top(ctx.params.topK))
```

CrQ 等价见 `resources/strategies/momentum_top10.crq`。

---

## 7. 待实现文件

| 文件 | 职责 |
|------|------|
| `crquant/sdk/StrategyLifecycle.scala` | 生命周期 trait |
| `crquant/sdk/StrategyContext.scala` | Context + Params |
| `crquant/sdk/CalendarApi.scala` | 日历 |
| `crquant/sdk/BarData.scala` | 行情视图 |
| `crquant/sdk/AccountApi.scala` | 账户只读 |
| `crquant/sdk/TradeApi.scala` | R1 rebalance |
| `crquant/sdk/SelectionApi.scala` | rank |
| `crquant/sdk/RunConfig.scala` | Commission, RunMode |
| `crquant/sdk/SdkRegistry.scala` | Agent JSON |
| `crquant/sdk/PortfolioStrategyContext.scala` | Context 实现 + bindRuntime |
| `crquant/sdk/PortfolioBarData.scala` | BarData 实现 |
| `crquant/sdk/StrategyHost.scala` | 对外入口 |
| `crquant/sdk/AmmoniteSession.scala` | 编译/加载 .sc |
| `crquant/sdk/StrategySdkRunner.scala` | runBacktest |
| `crquant/sdk/PortfolioBacktestLoop.scala` | 从 StrategyScriptRunner 抽出 |
| `resources/strategies/momentum_top10.sc` | 内置模板 |
| `test/.../StrategySdkIntegration.scala` | 单函数集成测 |

**改动现有**

| 文件 | 改动 |
|------|------|
| `StrategyBackend.scala` | source 优先 `.sc`，fallback `.crq` |
| `StrategySourceStore.scala` | 扩展名 + hash |
| `ScriptTools.scala` | SdkRegistry + `.sc` propose |
| `strategy.html` | 语法高亮 Scala；扩展名提示 |

---

## 8. 易错点

1. **下单时机**：`rebalanceEqualWeight` 在 `handleBar` 调用只 **登记** 目标，下一交易日 **开盘** 才成交；勿在 `beforeTrading` 调仓。
2. **rank 与 topK**：`rank` 返回全序；`top(k)` 与 `params.topK` 通常一致，但脚本可故意取更小 k。
3. **pool 覆盖**：UI `RunOverrides.pool` 仍覆盖 `params.pool`（与 CrQ 一致）。
4. **Ammonite  classpath**：必须含 `crquant` 全模块 + sdk；集成测试用 `examples` 同款 classpath。
5. **scriptHash**：对 **磁盘上的 .sc 全文** 做 hash；与 ResearchRun 关联，UI 后续可提示「结果与当前源码不一致」。
6. **迁移**：同一 strategy id 若仅有 `.crq`，继续可跑；首次保存 `.sc` 后 UI 默认编辑 `.sc`。
