# M.trade BigQuant 对齐

**目标**：补齐 [BigQuant 交易引擎 M.trade](https://bigquant.com/doc/module_trade.html) 与 crquant `StrategyLifecycle` + `M.trade.*` + `M.run.*` 之间的语义差距。

**现状**：策略路径可用（回测 / 纸面 live、常用下单 API）；缺 `prepare`、`can_trade`、`record`、`schedule_function` 等。

**依赖**：R2–R8 SDK、`PortfolioBacktestLoop`、`M.run.backtest/livePaper`、D/M bulk 研究链。

---

## 1. 三层对照

```text
BigQuant M.trade.v3          crquant（已有）
─────────────────────────────────────────────
prepare                      ❌
initialize                   StrategyLifecycle.initialize
before_trading_start         beforeTrading
handle_data                  handleBar
schedule_function            ⚠️ params.rebalance 子集
M.trade 引擎参数              RunConfig + RunOverrides
context.portfolio            M.portfolio.*
context.options              ⚠️ userStore（非同名）
BarData.current/history      D.current / D.history
order* / cancel / get_*      M.trade.*（大部分已有）
record → raw_perf            ❌
```

**不新增** `M.trade.v3(...)` 单体模块；继续 **`M.run.*` + lifecycle**，文档映射到 BigQuant 名称。

---

## 2. 分波交付

### 2.1 Wave 1（P0 — 本 spec 实现）

| 项 | BigQuant | crquant API |
|----|----------|-------------|
| **prepare** | 回测前一次，可改 instruments / options | `StrategyLifecycle.prepare(ctx)` |
| **context.options** | `context.options['k']` | `ctx.options: mutable.Map` + `T.setOption(ctx,k,v)` / `T.option(ctx,k)` |
| **can_trade** | `data.can_trade(sym)` | `D.canTrade(data, sym)` |
| **current_dt** | `data.current_dt` | `D.currentDt(data)` → `LocalDate` |
| **record** | `record(k=v)` → raw_perf | `T.record(ctx, Map)` → `data/research/records/{runId}.jsonl` |
| **order_lots** | 手数 × 100 | `M.trade.orderLots(ctx, sym, lots)` |

### 2.2 Wave 2（P1 — 保留设计，独立 spec）

| 项 | 说明 |
|----|------|
| **schedule_function** | `date_rules.week_start` 等 → `ScheduleRule` DSL |
| **initialize 内 set_commission** | `T.setCommission(ctx, buy, sell, min)` 覆盖 `RunConfig` |
| **volume_limit** | 单 bar 成交量占比上限 + 分单 |
| **order_price_field buy/sell** | open vs close 成交价配置 |
| **auto_cancel_non_tradable** | 停牌 / can_trade=false 自动撤单 |

### 2.3 不做（文档占位）

- `symbol()` / `symbols()` Equity 对象（继续用 `String`）
- StopOrder / StopLimitOrder 全套
- `set_long_only` / `set_max_leverage`
- VolumeShareSlippage 自定义模型
- `M.trade.v3` 全参数字面量
- `benchmark` 内置对比曲线（可后续接指数 D.historyData）
- 后复权 / 真实价格切换

---

## 3. Wave 1 设计

### 3.1 prepare

```scala
trait StrategyLifecycle:
  def prepare(ctx: StrategyContext): Unit = ()  // 新增，默认空
  // initialize / beforeTrading / handleBar ...
```

**调用时机**：`StrategySdkRunner.prepareContext` 内，`bindRuntime` 之后、`initialize` 之前，仅一次。

**ctx 可读**：

- `ctx.startDate` / `ctx.endDate`（来自 overrides / feeds）
- `ctx.instruments`（可写，覆盖 universe）
- `ctx.options`（与 userStore 分离）

**典型用法**（对齐 BigQuant prepare + bulk）：

```scala
def prepare(ctx: StrategyContext): Unit =
  val n1 = M.cachedGeneralFeatureExtractor(ctx.instruments, ctx.startDate, ctx.endDate, Seq("close_0"))
  ctx.options("panel") = n1.getOrElse(...)
```

### 3.2 context.options

```scala
trait StrategyContext:
  def options: mutable.Map[String, Any]  // 新增
  def userStore: mutable.Map[String, Any] // 保留，Agent 持久化
```

- `options`：回测会话内传递（对应 BigQuant `context.options`）
- `userStore`：跨 run 文件持久化（crquant 扩展）
- 脚本校验：`CrqValidator` / `ScriptTools` 允许 `ctx.options(...)`

### 3.3 D.canTrade / D.currentDt

```scala
object D:
  def canTrade(data: BarData, symbol: Symbol): Boolean
  def canTrade(data: BarData, symbols: Seq[Symbol]): Map[Symbol, Boolean]
  def currentDt(data: BarData): LocalDate
```

**canTrade v1 规则**（易错，需单测）：

| 条件 | 可交易 |
|------|--------|
| 当日无 bar | false |
| volume == 0 或 OHLC 全 NaN | false（停牌代理） |
| 在 universe 内且有有效 close | true |

### 3.4 T.record

```scala
object T:
  def record(ctx: StrategyContext, values: Map[String, Double]): Unit
  def record(ctx: StrategyContext, key: String, value: Double): Unit
```

- 写入 `dataRoot/research/records/{strategyId}/{tradingDay}.jsonl`
- 每行：`{"date":"...","k1":1.0,...}`
- 无 dataRoot 时仅 `ctx.log`（测试友好）
- 对齐 BigQuant `raw_perf` 自定义列的子集（不含完整 zipline perf 表）

### 3.5 M.trade.orderLots

```scala
M.trade.orderLots(ctx, symbol, lots: Int): OrderId
// 等价 order(ctx, symbol, lots * 100)
```

---

## 4. 引擎参数映射（文档）

| BigQuant `M.trade.v3` | crquant |
|----------------------|---------|
| `start_date` / `end_date` | `RunOverrides` / feeds 范围 |
| `instruments` | universe + `prepare` 可改 |
| `capital_base` | `RunConfig.initialCash` |
| `volume_limit` | Wave 2 |
| `order_price_field_*` | Wave 2（现默认 open） |
| `data_frequency` | Daily + 可选 Minute tick |
| `options` | `ctx.options` |
| `prepare` / `initialize` / `handle_data` | lifecycle |
| `plot_charts` | `T.plot` + ResearchStore 曲线 |

---

## 5. 文件清单

| 文件 | 变更 |
|------|------|
| `sdk/SdkApi.scala` | `prepare`；`StrategyContext.options/startDate/endDate/instruments` |
| `sdk/PortfolioStrategyContext.scala` | options、日期、instruments 可变 |
| `sdk/StrategySdkRunner.scala` | 调用 `prepare`；注入 options |
| `sdk/PortfolioBarData.scala` | 暴露 volume 供 canTrade |
| `sdk/SdkData.scala` | `D.canTrade` / `D.currentDt` |
| `sdk/SdkTool.scala` | `T.record` / `T.setOption` / `T.option` |
| `sdk/SdkModule.scala` | `M.trade.orderLots` |
| `sdk/SdkRegistry.scala` | trade 对齐文档 |
| `research/RecordArtifact.scala` | record JSONL 持久化 |
| `test/StrategySdkTradeIntegration.scala` | 单文件集成测 |

---

## 6. 易错点

| 点 | 说明 |
|----|------|
| prepare 只跑一次 | 勿在 prepare 里依赖 `tradingDayIndex` |
| options vs userStore | 脚本文档写清：options=会话，userStore=持久化 |
| canTrade 非真实停牌表 | v1 用 volume/OHLC 启发式；有 qlib 停牌字段后再增强 |
| record 路径 | 需 `setDataRoot`；与 `T.plot` 同模式 |
| order 仍下一开盘成交 | Wave 1 不改撮合；canTrade=false 时 Wave 2 才自动撤单 |

---

## 7. 集成测试（单函数）

`StrategySdkTradeIntegration`：

1. `prepare` 写入 `ctx.options("flag")`，`initialize` 读到
2. `D.canTrade` 对 volume=0 bar 返回 false
3. `T.record` 写 JSONL，文件存在且含 key
4. `M.trade.orderLots(ctx, sym, 1)` 等价 100 股订单
5. `SdkRegistry` 含 prepare / canTrade / record

---

## 8. BigQuant 示例迁移

```python
# BigQuant
def prepare(context):
    context.options['selected_data'] = ...
def handle_data(context, data):
    if data.can_trade(sym):
        order_target_percent(sym, 0.1)
```

```scala
// crquant
def prepare(ctx: StrategyContext): Unit =
  T.setOption(ctx, "selected_data", ...)
def handleBar(ctx: StrategyContext, data: BarData): Unit =
  if D.canTrade(data, sym) then
    M.trade.orderTargetPercent(ctx, sym, 0.1)
```
