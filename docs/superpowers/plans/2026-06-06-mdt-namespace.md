# R8 M/D/T 命名空间 Facade Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将策略脚本对外 API 重构为 BigQuant 风格的 `D.*` / `M.*` / `T.*` 全局 Facade；`StrategyContext` 公开面仅保留 params/config/userStore/runMode/log。

**Architecture:** 新增 `SdkData`/`SdkModule`/`SdkTool` 三个纯委托 Facade；`StrategyRuntime` 为 `private[sdk]` trait 承载 trade/selection/calendar 等；`PortfolioStrategyContext` 同时 extends 两者；示例与集成测一次性迁移。

**Tech Stack:** Scala 3 · dotty `ScalaScriptSession` · munit · mill `crquant.test`

**Spec:** [docs/superpowers/specs/2026-06-06-mdt-namespace-design.md](../specs/2026-06-06-mdt-namespace-design.md)

---

## File Map

| File | Responsibility |
|------|----------------|
| `crquant/src/crquant/sdk/SdkApi.scala` | 瘦 `StrategyContext` + `private[sdk] StrategyRuntime` |
| `crquant/src/crquant/sdk/SdkRuntime.scala` | `SdkRuntime(ctx)` 安全 cast 辅助 |
| `crquant/src/crquant/sdk/SdkData.scala` | `object D` |
| `crquant/src/crquant/sdk/SdkModule.scala` | `object M` + `M.trade` + `M.run` |
| `crquant/src/crquant/sdk/SdkTool.scala` | `object T` |
| `crquant/src/crquant/sdk/PortfolioStrategyContext.scala` | `with StrategyRuntime` |
| `crquant/src/crquant/sdk/SdkRegistry.scala` | M/D/T JSON 文档 |
| `crquant/resources/strategies/momentum_top10.sc` | canonical 示例 |
| `crquant/test/src/crquant/sdk/StrategySdkR8Integration.scala` | R8 集成测 |
| `crquant/test/src/crquant/sdk/StrategySdkR{2,3,6,7}Integration.scala` | 迁移 M/D |
| `crquant/src/crquant/agent/ScriptTools.scala` | tool 描述更新 |

---

### Task 1: StrategyRuntime + 瘦 StrategyContext

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkApi.scala`
- Create: `crquant/src/crquant/sdk/SdkRuntime.scala`

- [ ] **Step 1: 新建 SdkRuntime.scala**

```scala
package crquant.sdk

/** 包内访问 StrategyContext 运行时能力 */
private[sdk] object SdkRuntime:
  def apply(ctx: StrategyContext): StrategyRuntime =
    ctx match
      case rt: StrategyRuntime => rt
      case _ =>
        throw new IllegalStateException("StrategyContext 未绑定 StrategyRuntime（仅引擎内 PortfolioStrategyContext 合法）")
```

- [ ] **Step 2: 修改 SdkApi.scala — 拆分 StrategyContext / StrategyRuntime**

将 `abstract class StrategyContext` 改为仅：

```scala
abstract class StrategyContext:
  def params: StrategyParams
  def config: RunConfig
  def userStore: mutable.Map[String, Any]
  def runMode: RunMode
  def log(msg: String): Unit
```

新增（保留原有 CalendarApi / BarData / TradeApi 等 trait 不变，供 StrategyRuntime 引用）：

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

- [ ] **Step 3: 修改 PortfolioStrategyContext.scala**

```scala
final class PortfolioStrategyContext(...) extends StrategyContext with StrategyRuntime:
```

类体不变；删除已在 `StrategyContext` 中重复声明的 override（若有）。

- [ ] **Step 4: 编译验证**

Run: `cd /Users/meetai/source/quant/crquant && mill crquant.compile`
Expected: FAIL（测试仍用 `ctx.trade`，属预期；若无其他 compile error 则继续 Task 2）

---

### Task 2: object D（SdkData.scala）

**Files:**
- Create: `crquant/src/crquant/sdk/SdkData.scala`

- [ ] **Step 1: 实现 SdkData.scala**

```scala
package crquant.sdk

import java.time.{Instant, LocalDate}

/** D/数据 — 只读 Facade（BigQuant D.* 对齐） */
object D:
  def instruments(ctx: StrategyContext): Seq[Symbol] =
    SdkRuntime(ctx).instruments

  def tradingDay(ctx: StrategyContext): LocalDate =
    SdkRuntime(ctx).calendar.tradingDay

  def tradingDayIndex(ctx: StrategyContext): Int =
    SdkRuntime(ctx).calendar.tradingDayIndex

  def isRebalanceDay(ctx: StrategyContext): Boolean =
    SdkRuntime(ctx).calendar.isRebalanceDay

  def prevTradingDay(ctx: StrategyContext, from: LocalDate = tradingDay(ctx)): LocalDate =
    SdkRuntime(ctx).calendar.prevTradingDay(from)

  def nextTradingDay(ctx: StrategyContext, from: LocalDate = tradingDay(ctx)): LocalDate =
    SdkRuntime(ctx).calendar.nextTradingDay(from)

  def current(data: BarData, symbol: Symbol, field: BarField): Option[Double] =
    data.current(symbol, field)

  def history(
      data: BarData,
      symbol: Symbol,
      field: BarField,
      count: Int,
      freq: Frequency = Frequency.Daily,
  ): Vector[Double] =
    data.history(symbol, field, count, freq)

  def currentTime(data: BarData): Instant =
    data.currentTime
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`

---

### Task 3: object M + M.trade + M.run（SdkModule.scala）

**Files:**
- Create: `crquant/src/crquant/sdk/SdkModule.scala`

- [ ] **Step 1: 实现 SdkModule.scala**

```scala
package crquant.sdk

import crquant.research.ResearchRun
import crquant.workshop.{RunOverrides, StrategyCatalogEntry}
import java.nio.file.Path
import java.time.LocalDate

/** M/模块 — 选股、权重、交易 Facade（BigQuant M.* 对齐） */
object M:
  def rank(ctx: StrategyContext, factorId: FactorId, lookback: Int): RankResult =
    SdkRuntime(ctx).selection.rank(factorId, lookback)

  def rank(ctx: StrategyContext, factorId: String, lookback: Int): RankResult =
    FactorId.values.find(_.key == factorId.trim.toLowerCase) match
      case Some(id) => rank(ctx, id, lookback)
      case None     => RankResult(Vector.empty)

  def rankExpr(ctx: StrategyContext, exprId: String, lookback: Int): RankResult =
    SdkRuntime(ctx).selection.rankExpr(exprId, lookback)

  def loadWeights(ctx: StrategyContext, relativePath: String): Either[String, Unit] =
    SdkRuntime(ctx).loadWeights(relativePath)

  def weightsOn(ctx: StrategyContext, day: LocalDate): Option[Map[Symbol, Double]] =
    SdkRuntime(ctx).weights.weightsOn(day)

  def cash(ctx: StrategyContext): Double =
    SdkRuntime(ctx).account.cash

  def totalValue(ctx: StrategyContext): Double =
    SdkRuntime(ctx).account.totalValue

  def position(ctx: StrategyContext, symbol: Symbol): Option[Position] =
    SdkRuntime(ctx).account.position(symbol)

  object trade:
    def rebalanceEqualWeight(ctx: StrategyContext, symbols: Seq[Symbol]): Unit =
      SdkRuntime(ctx).trade.rebalanceEqualWeight(symbols)

    def rebalanceToWeights(ctx: StrategyContext, weights: Map[Symbol, Double]): Unit =
      SdkRuntime(ctx).trade.rebalanceToWeights(weights)

    def order(ctx: StrategyContext, symbol: Symbol, qty: Int,
              limitPrice: Option[Double] = None): OrderId =
      SdkRuntime(ctx).trade.order(symbol, qty, limitPrice)

    def orderTarget(ctx: StrategyContext, symbol: Symbol, targetQty: Int): OrderId =
      SdkRuntime(ctx).trade.orderTarget(symbol, targetQty)

    def orderTargetPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId =
      SdkRuntime(ctx).trade.orderTargetPercent(symbol, pct)

    def orderTargetValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId =
      SdkRuntime(ctx).trade.orderTargetValue(symbol, value)

    def orderValue(ctx: StrategyContext, symbol: Symbol, value: Double): OrderId =
      SdkRuntime(ctx).trade.orderValue(symbol, value)

    def orderPercent(ctx: StrategyContext, symbol: Symbol, pct: Double): OrderId =
      SdkRuntime(ctx).trade.orderPercent(symbol, pct)

    def cancelOrder(ctx: StrategyContext, orderId: OrderId): Boolean =
      SdkRuntime(ctx).trade.cancelOrder(orderId)

    def openOrders(ctx: StrategyContext): Seq[SdkOrder] =
      SdkRuntime(ctx).orders.openOrders

    def orders(ctx: StrategyContext): Seq[SdkOrder] =
      SdkRuntime(ctx).orders.orders

    def trades(ctx: StrategyContext): Seq[SdkTrade] =
      SdkRuntime(ctx).orders.trades

    def order(ctx: StrategyContext, id: OrderId): Option[SdkOrder] =
      SdkRuntime(ctx).orders.order(id)

  object run:
    def backtest(
        root: Path,
        entry: StrategyCatalogEntry,
        source: String,
        overrides: RunOverrides = RunOverrides(),
        strategyId: String,
        isDefault: Boolean = false,
    ): Either[String, ResearchRun] =
      StrategySdkRunner.runBacktest(root, entry, source, overrides, strategyId, isDefault)

    def livePaper(
        root: Path,
        entry: StrategyCatalogEntry,
        source: String,
        overrides: RunOverrides = RunOverrides(),
        strategyId: String,
        isDefault: Boolean = false,
    ): Either[String, ResearchRun] =
      StrategySdkRunner.runLivePaper(root, entry, source, overrides, strategyId, isDefault)
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`

---

### Task 4: object T（SdkTool.scala）

**Files:**
- Create: `crquant/src/crquant/sdk/SdkTool.scala`

- [ ] **Step 1: 实现 SdkTool.scala**

```scala
package crquant.sdk

import crquant.workshop.EngineRegistry

/** T/工具 — 无状态 Facade */
object T:
  def log(ctx: StrategyContext, msg: String): Unit =
    ctx.log(msg)

  def factorsJson: String =
    EngineRegistry.capabilitiesJson

  def bigquantMapJson: String =
    """{
      |"D.instruments":"D.instruments(ctx)",
      |"D.history_data":"D.history(data,sym,field,n)",
      |"data.current":"D.current(data,sym,field)",
      |"handle_data":"handleBar(ctx,data)",
      |"initialize":"initialize(ctx)",
      |"context.portfolio.cash":"M.cash(ctx)",
      |"context.portfolio.total_value":"M.totalValue(ctx)",
      |"order":"M.trade.order(ctx,...)",
      |"order_target_percent":"M.trade.orderTargetPercent(ctx,...)",
      |"order_value":"M.trade.orderValue(ctx,...)",
      |"order_percent":"M.trade.orderPercent(ctx,...)",
      |"cancel_order":"M.trade.cancelOrder(ctx,...)",
      |"M.trade.v2":"M.run.backtest / StrategySdkRunner",
      |"rank":"M.rank(ctx,factorId,lookback)",
      |"T.plot":"未实现 R8"
      |}""".stripMargin
```

- [ ] **Step 2: 编译**

Run: `mill crquant.compile`

---

### Task 5: R8 集成测（TDD 验收）

**Files:**
- Create: `crquant/test/src/crquant/sdk/StrategySdkR8Integration.scala`

- [ ] **Step 1: 写 StrategySdkR8Integration.scala**

```scala
package crquant.sdk

import crquant.data.{AShareCostConfig, SampleData}
import crquant.script.StrategySourceStore
import java.time.Instant
import munit.FunSuite

class StrategySdkR8Integration extends FunSuite:

  private val day = Instant.parse("2024-06-01T09:00:00Z")

  test("D.isRebalanceDay delegates to runtime"):
    val ctx = PortfolioStrategyContext()
    val dailyA = SampleData.dailyBars("A", day, days = 5, seed = 1L)
    val dailyB = SampleData.dailyBars("B", day, days = 5, seed = 2L)
    val feeds = Map("A" -> dailyA, "B" -> dailyB)
    val lifecycle = new StrategyLifecycle:
      def handleBar(c: StrategyContext, data: BarData): Unit = ()
    PortfolioBacktestLoop.run(
      lifecycle, ctx, feeds, None, topK = 2,
      cost = AShareCostConfig.Default,
    )
    assert(D.tradingDay(ctx).getYear >= 2020)

  test("M.trade.orderValue registers pending order"):
    val daily = SampleData.dailyBars("000001", day, days = 3, seed = 1L)
    val feeds = Map("000001" -> daily, "000002" -> SampleData.dailyBars("000002", day, 3, seed = 2L))
    val ctx = PortfolioStrategyContext()
    val lifecycle = new StrategyLifecycle:
      def handleBar(c: StrategyContext, data: BarData): Unit =
        M.trade.orderValue(c, "000001", 5000.0)
    PortfolioBacktestLoop.run(
      lifecycle, ctx, feeds, None, topK = 2,
      cost = AShareCostConfig.Default.copy(commissionRate = 0, slippageBps = 0),
    )
    assert(M.trade.openOrders(ctx).nonEmpty || M.trade.orders(ctx).nonEmpty)

  test("momentum_top10.sc validates with D/M API"):
    val src = StrategySourceStore.builtinSc("momentum_top10").get
    assert(src.contains("D.isRebalanceDay"))
    assert(src.contains("M.rank"))
    assert(src.contains("M.trade.rebalanceEqualWeight"))
    assert(ScalaScriptSession.validate(src).isRight)

  test("SdkRegistry documents M/D/T namespaces"):
    val json = SdkRegistry.apiDocJson
    assert(json.contains(""""namespaces":["D","M","T"]"""))
    assert(!json.contains("ctx.trade"))
    assert(json.contains("bigquantMap"))
```

- [ ] **Step 2: 运行 R8 测试（预期 FAIL — 示例与 Registry 未迁移）**

Run: `mill crquant.test crquant.test.src.crquant.sdk.StrategySdkR8Integration`
Expected: FAIL on momentum_top10 / SdkRegistry assertions

---

### Task 6: 迁移 momentum_top10.sc

**Files:**
- Modify: `crquant/resources/strategies/momentum_top10.sc`

- [ ] **Step 1: 替换 handleBar 为 D/M 写法**

```scala
import crquant.sdk._

object Strategy extends StrategyLifecycle:

  override def initialize(ctx: StrategyContext): Unit =
    ctx.params.pool = "watchlist"
    ctx.params.topK = 10
    ctx.params.lookback = 20
    ctx.params.rebalance = "monthly_first"
    ctx.config.commission = Commission.aShareDefault

  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
    if !D.isRebalanceDay(ctx) then return
    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
```

- [ ] **Step 2: 验证编译**

Run: `mill crquant.test crquant.test.src.crquant.sdk.StrategySdkIntegration`  
Expected: `builtin .sc template loads and validates` PASS

---

### Task 7: 迁移 R2/R3/R6/R7 集成测

**Files:**
- Modify: `crquant/test/src/crquant/sdk/StrategySdkR2Integration.scala`
- Modify: `crquant/test/src/crquant/sdk/StrategySdkR3Integration.scala`
- Modify: `crquant/test/src/crquant/sdk/StrategySdkR6Integration.scala`
- Modify: `crquant/test/src/crquant/sdk/StrategySdkR7Integration.scala`

- [ ] **Step 1: 全局替换规则**

| 旧 | 新 |
|----|-----|
| `ctx.trade.` | `M.trade.`（第一个参数加 `ctx,`） |
| `ctx.orders.` | `M.trade.`（openOrders/orders/trades/order 见 SdkModule） |
| `ctx.account.` | `M.`（cash/totalValue/position） |
| `ctx.calendar.isRebalanceDay` | `D.isRebalanceDay(ctx)` |
| `ctx.selection.rankExpr` | `M.rankExpr(ctx, ...)` |
| `ctx.loadWeights` | `M.loadWeights(ctx, ...)` |
| `ctx.weights.weightsOn` | `M.weightsOn(ctx, ...)` |

**R2 示例片段：**

```scala
val id = M.trade.orderTargetPercent(ctx, "000001", 0.1)
assert(M.trade.openOrders(ctx).nonEmpty)
```

**R2 内嵌脚本字符串：**

```scala
|    M.trade.orderTargetPercent(ctx, "000001", 0.1)
```

- [ ] **Step 2: 全量测试**

Run: `mill crquant.test`
Expected: ALL PASS

---

### Task 8: SdkRegistry M/D/T 文档

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkRegistry.scala`

- [ ] **Step 1: 重写 apiDocJson**

```scala
def apiDocJson: String =
  val ex = StrategySourceStoreLike.exampleSc.getOrElse("")
  s"""{
    |"namespaces":["D","M","T"],
    |"D":{"methods":["instruments","tradingDay","isRebalanceDay","prevTradingDay","nextTradingDay","current","history","currentTime"]},
    |"M":{"methods":["rank","rankExpr","loadWeights","weightsOn","cash","totalValue","position"],
    |     "trade":["rebalanceEqualWeight","rebalanceToWeights","order","orderTarget","orderTargetPercent","orderTargetValue","orderValue","orderPercent","cancelOrder","openOrders","orders","trades","order"],
    |     "run":["backtest","livePaper"]},
    |"T":{"methods":["log","factorsJson","bigquantMapJson"]},
    |"lifecycle":["initialize","beforeTrading","handleBar","afterTrading","handleOrder","handleTrade","handleTick"],
    |"ctxFields":["params.pool","params.topK","params.lookback","params.rebalance","config.commission","config.slippageBps","config.tickImmediate","userStore","runMode"],
    |"runModes":["Backtest","Live"],
    |"factors":[{"id":"momentum","factorId":"FactorId.Momentum"},{"id":"return","factorId":"FactorId.Return"}],
    |"rankExpr":["momentum","return"],
    |"scriptExt":".sc",
    |"pattern":"import crquant.sdk._ ; object Strategy extends StrategyLifecycle",
    |"bigquantMap":${T.bigquantMapJson},
    |"example":${jsonStr(ex)}
    |}""".stripMargin
```

- [ ] **Step 2: 运行 R8 + SdkIntegration 测试**

Run: `mill crquant.test crquant.test.src.crquant.sdk.StrategySdkR8Integration`
Expected: PASS

---

### Task 9: Agent 工具描述

**Files:**
- Modify: `crquant/src/crquant/agent/ScriptTools.scala`

- [ ] **Step 1: 更新 ScriptApiTool description**

```scala
def description =
  "Return strategy SDK API docs: M/D/T namespaces (BigQuant-style), factors, and .sc example templates."
```

- [ ] **Step 2: 全量测试**

Run: `mill crquant.test`
Expected: ALL PASS

---

### Task 10: 文档注脚

**Files:**
- Modify: `docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md`（§1 表格后追加）
- Modify: `roadmap.md`（SDK 行追加 R8）

- [ ] **Step 1: ammonite-sdk-design 追加段落**

在 §1 核心决策表格后添加：

```markdown
> **R8 更新（2026-06-06）**：脚本对外 API 改为 M/D/T Facade，见 [mdt-namespace-design.md](./2026-06-06-mdt-namespace-design.md)。`ctx.trade.*` 不再作为脚本公开 API。
```

- [ ] **Step 2: roadmap 已交付块追加**

```text
→ R8  M/D/T Facade（D/M/T 命名空间 · StrategyRuntime · 示例/测试迁移）
```

---

## Spec Coverage Checklist

| Spec § | Task |
|--------|------|
| §3 D API | Task 2 |
| §3 M API + M.trade + M.run | Task 3 |
| §3 T API | Task 4 |
| §3.4 瘦 StrategyContext + StrategyRuntime | Task 1 |
| §4 示例脚本 | Task 6 |
| §5 测试迁移 | Task 7 |
| §6 SdkRegistry | Task 8 |
| §8 R8 集成测 | Task 5 |
| Agent 文档 | Task 9 |

---

## Execution Handoff

Plan complete and saved to `docs/superpowers/plans/2026-06-06-mdt-namespace.md`.

**Two execution options:**

1. **Subagent-Driven (recommended)** — 每 Task 派生子 agent，Task 间 review  
2. **Inline Execution** — 本会话按 Task 1→10 顺序实现，每 2–3 Task checkpoint

**Which approach?**
