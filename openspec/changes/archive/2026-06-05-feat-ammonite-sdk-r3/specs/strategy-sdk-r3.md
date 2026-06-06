# Spec: strategy-sdk R3

## BigQuant → crquant 对照（本 change 目标）

| BigQuant | crquant.sdk R3 | 说明 |
|----------|----------------|------|
| `order_value(instrument, value)` | `trade.orderValue(symbol, value)` | 按金额买卖，非目标仓位 |
| `order_percent(instrument, pct)` | `trade.orderPercent(symbol, pct)` | 占**当前权益**比例，非 target |
| `cancel_order(id)` | `trade.cancelOrder(orderId)` | 仅撤 **Pending**（未开盘执行） |
| `get_order(id)` | `orders.order(id)` | 单笔查询 |
| `context.rebalance_period` / N 日调仓 | `params.rebalance` 引擎化 | `monthly_first` / `weekly_first` / `every_n_days` |
| `context.data` + weight 列 | `ctx.weights: WeightTable` 或 CSV 加载 | `trade.rebalanceToWeights(map)` |
| `handle_data_weight_based` | `trade.rebalanceToWeights` | 按权重表调仓，非等权 |
| `dai.query` 批量因子 | `selection.rankExpr(exprId)` 或 `FactorId` 扩展 | 接 `ExprEval` / `EngineRegistry` |
| `context.logger` | `ctx.log(msg)` | 写 `out/crquant-ui.log` 或 SLF4J |
| `get_position` cost | `Position.avgCost` | 从 `PortfolioBroker` 跟踪成本 |
| `set_slippage` | `config.slippageBps` 或 `RunConfig.slippage` | 与 commission 并列 |
| `limit_price` | `order(..., limitPrice)` | 开盘撮合时校验，不满足则 Rejected |

**仍不在 R3**：`handle_tick`、L2、`add_account`、期货 dominant、实盘 `RunMode.LIVE`、分钟 `history`。

---

## API 草案

### TradeApi 扩展

```scala
trait TradeApi:
  // R2 已有 ...
  def orderValue(symbol: Symbol, value: Double): OrderId
  def orderPercent(symbol: Symbol, pct: Double): OrderId      // 相对当前 totalValue
  def cancelOrder(orderId: OrderId): Boolean
  def rebalanceToWeights(weights: Map[Symbol, Double]): Unit  // sum≈1，T+1 开盘
```

### OrderQueryApi 扩展

```scala
def order(id: OrderId): Option[SdkOrder]
```

### Rebalance 引擎

```scala
// StrategyParams.rebalance 取值
"monthly_first"   // 现有
"weekly_first"    // 每周第一个交易日
"every_n_days:5"  // 每 N 个交易日
```

实现：`RebalanceSchedule` 扩展，供 `calendar.isRebalanceDay` 使用。

### WeightTable

```scala
trait WeightTableApi:
  /** 当日 symbol → weight；无则 None */
  def weightsOn(day: LocalDate): Option[Map[Symbol, Double]]

// 加载：initialize 内 ctx.loadWeights("path/to/weights.csv")
// CSV: date,symbol,weight
```

### Selection 扩展

```scala
trait SelectionApi:
  def rank(factorId: FactorId, lookback: Int): RankResult
  def rankExpr(expr: String, asOf: LocalDate): RankResult   // TODO: 白名单字段
```

---

## 文件清单（实现时）

| 文件 | 改动 |
|------|------|
| `SdkApi.scala` | TradeApi / OrderQueryApi / WeightTableApi |
| `SdkOrders.scala` | PendingOrder.ValueOrder / PercentOrder |
| `PortfolioTradeGateway.scala` | cancel + 新 pending 类型 |
| `PortfolioBroker.scala` | avgCost 跟踪；orderValue/Percent 执行 |
| `RebalanceSchedule.scala` | weekly / every_n_days |
| `WeightTable.scala` | CSV 加载 + WeightTableApi 实现 |
| `PortfolioBacktestLoop.scala` | rebalance 参数传入 schedule |
| `ExprEvalSelection.scala` | rankExpr 适配 |
| `SdkRegistry.scala` | 文档 JSON |
| `StrategySdkR3Integration.scala` | 单函数集成测 |

---

## 易错点

1. **orderPercent vs orderTargetPercent**：前者相对**当前**权益增量下单；后者是**目标**仓位占比。
2. **cancelOrder**：只能撤 pending 队列；已开盘执行不可撤。
3. **rebalanceToWeights**：权重和不必严格 1.0，引擎按 totalValue 缩放。
4. **rankExpr**：必须走白名单，禁止任意代码执行。
