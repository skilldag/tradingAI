# R8：M/D/T 命名空间 Facade（BigQuant 风格）

**目标**：策略脚本对外 API 统一为 `D.*` / `M.*` / `T.*`，与 BigQuant [模块和API概览](https://bigquant.com/doc/module_and_api_overview.html) 心智一致；**直接重构**，不保留 `ctx.trade.*` 等双轨写法。

**依赖**：SDK R1–R7（`StrategyContext` 内部实现、`PortfolioBacktestLoop`、`StrategySdkRunner`）。

**取代**：ammunite-sdk-design §1「API 风格 B — `ctx.trade.*`」作为**脚本侧**对外写法；内部 trait 保留，脚本不可见。

---

## 1. 核心决策

| 决策 | 说明 |
|------|------|
| 对外 API | 全局 Facade：`D` / `M` / `T`（方案 A） |
| `StrategyContext` 公开面 | 仅 `params` / `config` / `userStore` / `runMode` / `log` |
| 交易/选股/日历/账户 | 经 `M.*` / `D.*` 访问；实现 trait 降为 `private[sdk]` |
| 迁移策略 | **一次性重构**示例、集成测、`SdkRegistry`；无 deprecation 双轨 |
| 内部实现 | Facade 纯委托；`PortfolioStrategyContext` 逻辑不变 |
| 非目标 | BigQuant `M.xxx.vN` 管道、模块缓存、`DataSource` DAG、自由 bigexpr |

---

## 2. 命名空间语义

| NS | 职责 | 规则 |
|----|------|------|
| **D** | 只读数据 | 日历、标的、Bar 读 |
| **M** | 计算与副作用 | rank、权重、交易、Runner |
| **T** | 无状态工具 | 因子元数据、BigQuant 对照、log 快捷 |

`ctx.params` / `ctx.config` 对齐 BigQuant `context.options` + 初始化配置，**不** D/M 化。

---

## 3. 公开 API 清单

### 3.1 D — 数据

```scala
object D:
  def instruments(ctx: StrategyContext): Seq[Symbol]
  def tradingDay(ctx: StrategyContext): LocalDate
  def tradingDayIndex(ctx: StrategyContext): Int
  def isRebalanceDay(ctx: StrategyContext): Boolean
  def prevTradingDay(ctx: StrategyContext, from: LocalDate = tradingDay(ctx)): LocalDate
  def nextTradingDay(ctx: StrategyContext, from: LocalDate = tradingDay(ctx)): LocalDate

  def current(data: BarData, symbol: Symbol, field: BarField): Option[Double]
  def history(data: BarData, symbol: Symbol, field: BarField, count: Int,
              freq: Frequency = Frequency.Daily): Vector[Double]
  def currentTime(data: BarData): Instant
```

BigQuant 对照：`D.instruments` · `D.trading_days` · `data.current` / `history`。

### 3.2 M — 逻辑 / 交易

```scala
object M:
  def rank(ctx: StrategyContext, factorId: FactorId, lookback: Int): RankResult
  def rank(ctx: StrategyContext, factorId: String, lookback: Int): RankResult
  def rankExpr(ctx: StrategyContext, exprId: String, lookback: Int): RankResult

  def loadWeights(ctx: StrategyContext, relativePath: String): Either[String, Unit]
  def weightsOn(ctx: StrategyContext, day: LocalDate): Option[Map[Symbol, Double]]

  def cash(ctx: StrategyContext): Double
  def totalValue(ctx: StrategyContext): Double
  def position(ctx: StrategyContext, symbol: Symbol): Option[Position]

  object trade:
    def rebalanceEqualWeight(ctx: StrategyContext, symbols: Seq[Symbol]): Unit
    def rebalanceToWeights(ctx: StrategyContext, weights: Map[Symbol, Double]): Unit
    def order(ctx: StrategyContext, symbol: Symbol, qty: Int,
              limitPrice: Option[Double] = None): OrderId
    def orderTarget(ctx: StrategyContext, symbol: Symbol, targetQty: Int): OrderId
    def orderTargetPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId
    def orderTargetValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId
    def orderValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId
    def orderPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId
    def cancelOrder(ctx: StrategyContext, orderId: OrderId): Boolean
    def openOrders(ctx: StrategyContext): Seq[SdkOrder]
    def orders(ctx: StrategyContext): Seq[SdkOrder]
    def trades(ctx: StrategyContext): Seq[SdkTrade]
    def order(ctx: StrategyContext, id: OrderId): Option[SdkOrder]

  object run:   // 平台侧；用户脚本一般不 import
    def backtest(...): Either[String, ResearchRun]
    def livePaper(...): Either[String, ResearchRun]
```

BigQuant 对照：`M.trade` · 横截面 rank（简化版 `M.general_feature_extractor` + rank）。

### 3.3 T — 工具

```scala
object T:
  def log(ctx: StrategyContext, msg: String): Unit
  def factorsJson: String          // EngineRegistry 因子列表
  def bigquantMapJson: String      // BigQuant API → crquant M/D/T 静态对照
```

R8 不做 `T.plot`（UI 已有 ResearchStore 曲线）。

### 3.4 StrategyContext（瘦身后）

```scala
abstract class StrategyContext:
  def params: StrategyParams
  def config: RunConfig
  def userStore: mutable.Map[String, Any]
  def runMode: RunMode
  def log(msg: String): Unit   // 保留；T.log 委托于此
```

`instruments` / `calendar` / `trade` / `selection` / `account` / `orders` / `weights` / `loadWeights` **从公开 trait 移除**，改由 `private[sdk]` 扩展：

```scala
private[sdk] trait StrategyRuntime:
  def instruments: Seq[Symbol]
  def calendar: CalendarApi
  def account: AccountApi
  def trade: TradeApi
  def orders: OrderQueryApi
  def selection: SelectionApi
  def weights: WeightTableApi
  def loadWeights(relativePath: String): Either[String, Unit]
```

`PortfolioStrategyContext extends StrategyContext with StrategyRuntime`。

`D` / `M` 通过 `ctx.asInstanceOf[StrategyRuntime]` 或 `StrategyRuntime(ctx)` 辅助函数访问（同包）。

---

## 4. 策略脚本示例（canonical）

```scala
import crquant.sdk._

object Strategy extends StrategyLifecycle:

  override def initialize(ctx: StrategyContext): Unit =
    ctx.params.pool = "watchlist"
    ctx.params.topK = 10
    ctx.params.lookback = 20
    ctx.config.commission = Commission.aShareDefault

  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
    if !D.isRebalanceDay(ctx) then return
    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
```

---

## 5. 文件与改动

| 文件 | 改动 |
|------|------|
| `SdkData.scala` | 新建 `object D` |
| `SdkModule.scala` | 新建 `object M` + `M.trade` + `M.run` |
| `SdkTool.scala` | 新建 `object T` |
| `SdkApi.scala` | `StrategyContext` 瘦身；`StrategyRuntime` private[sdk] |
| `PortfolioStrategyContext.scala` | `with StrategyRuntime` |
| `SdkRegistry.scala` | `apiDocJson` 改为 M/D/T 树 + `bigquantMap` |
| `resources/strategies/momentum_top10.sc` | D/M 写法 |
| `resources/strategies/momentum_sma.sc` | 若有 ctx.* 一并改 |
| `test/.../StrategySdkR2–R7Integration.scala` | `ctx.trade` → `M.trade` 等 |
| `test/.../StrategySdkR8Integration.scala` | Facade 委托一致性 + 示例回测 |
| `docs/.../ammonite-sdk-design.md` | 注脚：脚本 API 以本文为准 |

**引擎循环**（`PortfolioBacktestLoop` / `PortfolioLiveLoop`）仍用 `ctx.tradeGateway` 等 **实现细节**，不改语义。

---

## 6. SdkRegistry 文档结构

```json
{
  "namespaces": ["D", "M", "T"],
  "D": { "methods": [...] },
  "M": { "methods": [...], "trade": {...}, "run": {...} },
  "T": { "methods": [...] },
  "ctxFields": ["params.pool", "params.topK", "config.commission", "userStore", "runMode"],
  "lifecycle": [...],
  "bigquantMap": { "handle_data": "handleBar", "context.order_value": "M.trade.orderValue", ... },
  "example": "..."
}
```

Agent `crquant_script_api` 自动获得新结构；`ScriptTools` 描述改为「M/D/T Facade」。

---

## 7. 易错点

1. **脚本编译**：`.sc` 若仍写 `ctx.trade.*` → 编译失败（故意 breaking，一次性迁移）。
2. **M.trade vs orderPercent vs orderTargetPercent**：R3 语义不变，文档保留对照。
3. **Bar 读**：必须用 `data` 参数 `D.history(data, ...)`，lifecycle 不注入 data 到 D。
4. **StrategyRuntime cast**：仅 `crquant.sdk` 包内；禁止脚本 extends `StrategyRuntime`。
5. **CrQ `.crq`**：不在 R8 范围；仍走 `PortfolioContext`，后续可另 spec 对齐或冻结。

---

## 8. 测试

单文件 `StrategySdkR8Integration.scala`：

1. `M.rank` / `M.trade.orderValue` 与直接 `StrategyRuntime` 行为一致
2. `momentum_top10.sc`（D/M 版）编译 + 回测 equity 非空
3. `SdkRegistry.apiDocJson` 含 `"namespaces":["D","M","T"]`，无 `ctx.trade` 于 `ctxMethods`

---

## 9. 后续（非 R8）

| 阶段 | 内容 |
|------|------|
| P1 | `M.rankExpr` 接真 `FactorExpr`；可选 `D.features` bulk 读 |
| P2 | `T.plot`；`M.run` UI 暴露 |
| 远期 | `M.label` / `M.join` 等研究管道 Facade（独立 spec） |

---

## 10. BigQuant 对照（脚本侧）

| BigQuant | crquant R8 |
|----------|------------|
| `D.instruments` | `D.instruments(ctx)` |
| `D.history_data` | `D.history(data, sym, field, n)` |
| `data.current` | `D.current(data, sym, field)` |
| `handle_data` | `handleBar` |
| `initialize(context)` | `initialize(ctx)` |
| `context.portfolio` | `M.cash` / `M.totalValue` / `M.position` |
| `order` / `order_target*` | `M.trade.order*` |
| `order_value` / `order_percent` | `M.trade.orderValue` / `orderPercent` |
| `cancel_order` | `M.trade.cancelOrder` |
| 因子横截面 rank | `M.rank` / `M.rankExpr` |
| `M.trade.v2(...)` | `M.run.backtest` / lifecycle + Runner |
| `T.plot` | 未实现（R8） |
