# D API BigQuant 对齐（bulk + 回调双层 + 因子计算）

**目标**：`object D` 与 [BigQuant D/数据](https://bigquant.com/doc/data_introduction.html) 接口名与语义对齐；保留 R8 回调内 API，新增平台级 bulk 读；**本迭代实现因子计算**（`FactorExpr` 统一路径）。

**依赖**：SDK R8（`SdkData.scala`）、`DataHub` / `FieldStore` / `CalendarIndex`、`FactorExpr` / `ExprEval`。

**用户决策**：
- `D.features` v1 = 完整 `{field}_{lag}` + OHLCV 五字段，lag `0..120`
- 暂不做的能力**保留设计**（文档留接口占位，本迭代不实现）
- **计算因子本迭代要做**

---

## 1. 本迭代交付 vs 保留设计

### 1.1 本迭代交付

| 类别 | 内容 |
|------|------|
| D bulk | `tradingDays` · `instruments(start,end,market)` · `historyData` · `features` |
| **因子计算** | `FactorCatalog` · `D.factorValues` · `ExprEvalSelection` 修复 · `M.rank`/`M.rankExpr` 统一 |
| 绑定 | `DDataHub.bind`（Runner / SelectionRunner / 测试） |
| 文档 | `SdkRegistry` / `bigquantMap` 更新 |

### 1.2 保留设计（本迭代不做，接口占位供后续）

以下条目**保留在架构设计内**，实现留空或返回 `Left("not implemented")`，不在本迭代删改 spec。

#### D.financial_statements（财报）

```scala
// 后续：接 qlib 财务扩展包或独立 CSV
def financialStatements(
    instruments: Seq[Symbol],
    startDate: LocalDate,
    endDate: LocalDate,
    fields: Seq[String],
): Either[String, HistoryPanel]
```

#### BigQuant 2000+ 预计算因子库

- 平台侧离线因子表 bulk 导入；非运行时 `FactorExpr` 计算
- 后续 `D.features` 可扩展为读预计算列名（与 `{field}_{lag}` 并列注册）

#### 扩展行情字段

`turn` / `suspended` / `amount` / `price_limit_status` 等 — bin 有、Bar 未带；后续扩展 `HistoryField` 与 `DFeatureParser` 白名单。

#### minute bulk

`historyData` / `features` / `factorValues` 的 `Frequency.Minute` — 本迭代参数可传，非 Daily 返回明确错误；后续接 `MinuteBarStore` 面板读。

#### 多市场

`Market.CnFund` 等 — 本迭代仅 `CnStockA`；其他 market 返回 `Left`，枚举预留。

#### 自由 bigexpr（无代码表达式）

BigQuant 表达式引擎级衍生因子 — 后续独立 spec；本迭代只用 `FactorCatalog` 白名单 + `FactorExpr` AST。

---

## 2. 双层结构

```text
┌─────────────────────────────────────────────────────────┐
│  D 回调层（已有，不动）                                    │
│  tradingDay · instruments(ctx) · current · history(data) │
│  ← handleBar / handleTick 事件循环                        │
└─────────────────────────────────────────────────────────┘
┌─────────────────────────────────────────────────────────┐
│  D bulk 层（新增）                                        │
│  tradingDays · instruments · historyData · features      │
│  factorValues  ← 计算因子（FactorExpr）                    │
│  ← DataHub + FieldStore                                   │
└─────────────────────────────────────────────────────────┘
         │
         ▼
┌─────────────────────────────────────────────────────────┐
│  FactorCatalog → FactorExpr → ExprEval                    │
│  统一 M.rank · M.rankExpr · scan · D.factorValues         │
└─────────────────────────────────────────────────────────┘
```

BigQuant 对照：

| BigQuant | crquant |
|----------|---------|
| `D.trading_days` | `D.tradingDays` |
| `D.instruments` | `D.instruments(startDate, endDate, market)` |
| `D.history_data` | `D.historyData` |
| `D.features` | `D.features`（原始滞后特征） |
| 表达式衍生因子 | `D.factorValues`（crquant 计算，BigQuant 多已预计算） |
| `data.current` / `history` | `D.current` / `D.history(data,…)` |

---

## 3. 数据绑定

```scala
private[sdk] object DDataHub:
  private var hub: Option[DataHub] = None
  def bind(h: DataHub): Unit = hub = Some(h)
  def requireHub: Either[String, DataHub] =
    hub.toRight("D bulk API: set QLIB_DATA_ROOT and bind DataHub")
```

**bind 调用点**：`StrategySdkRunner` · `SelectionRunner` · 集成测。

---

## 4. D bulk API

### 4.1 tradingDays / instruments / historyData

（与上一版相同，略）

```scala
def tradingDays(startDate, endDate, market = CnStockA): Either[String, Seq[LocalDate]]
def instruments(startDate, endDate, market = CnStockA): Either[String, Seq[Symbol]]
def historyData(instruments, startDate, endDate, fields, frequency = Daily, groupedByInstrument = true): Either[String, HistoryPanel]
```

- `instruments` bulk：qlib 存在 + 区间内有效 close
- `D.instruments(ctx)` 保留为策略 universe 扩展

### 4.2 features — 原始滞后特征

```scala
def features(
    instruments: Seq[Symbol],
    startDate: LocalDate,
    endDate: LocalDate,
    fields: Seq[String],   // "close_0", "volume_7"
    frequency: Frequency = Frequency.Daily,
    groupedByInstrument: Boolean = true,
): Either[String, FeaturePanel]
```

- 语法：`^(open|high|low|close|volume)_(\d+)$`，lag `0..120`
- `close_7` = 向前第 7 **交易日**（[因子库文档](https://bigquant.com/doc/data_features.html)）
- 实现：`CalendarIndex` + `FieldStore` / `AlignedSeries`

---

## 5. 因子计算（本迭代必做）

### 5.1 FactorCatalog

```scala
/** 白名单计算因子 id → FactorExpr（参数化 lookback） */
object FactorCatalog:
  def expr(factorId: String, lookback: Int): Either[String, FactorExpr]
  // momentum → Return(Field("close"), lookback)
  // return   → Return(Field("close"), lookback)  // v1 与 momentum 同式，rank 语义一致
```

- 扩展 `SdkExprCatalog` 或合并：`parse(id)` + `expr(id, lookback)`
- **禁止**任意 AST 字符串；仅白名单 id

### 5.2 D.factorValues — bulk 计算因子面板

```scala
def factorValues(
    instruments: Seq[Symbol],
    startDate: LocalDate,
    endDate: LocalDate,
    factorId: String,           // "momentum" | "return"
    lookback: Int = 20,
    frequency: Frequency = Frequency.Daily,
    groupedByInstrument: Boolean = true,
): Either[String, FeaturePanel]
```

**语义**：
- 对每个 `(instrument, date)` 用 `ExprEval.evalSeries` + `valueAt` 求因子值
- 输出列名：`${factorId}_${lookback}`（如 `momentum_20`）
- 与 `D.features` 共用 `FeaturePanel` / `FeatureRow`

**与 BigQuant 关系**：BigQuant 大量因子已预计算进 `D.features`；crquant v1 用 `FactorExpr` **运行时计算**等价物，后续可切换读预计算表而不改 API 形状。

### 5.3 统一消费路径

```text
FactorCatalog.expr(id, lookback)
       ↓
ExprEval.rankCross / evalSeries + valueAt
       ↓
┌──────────────────┬─────────────────────┬────────────────────┐
│ D.factorValues   │ M.rankExpr(ctx,…)   │ SelectionRunner scan │
│ (bulk 面板)      │ (回调横截面)         │ (UC2)                │
└──────────────────┴─────────────────────┴────────────────────┘
```

**必改**：

| 文件 | 改动 |
|------|------|
| `ExprEvalSelection.scala` | 按 `exprId` 调 `FactorCatalog`，**禁止**写死 `Return(close, lb)` 忽略 id |
| `PortfolioSdkRank.scala` | `M.rank` / `rankExprOnDay` 走 `FactorCatalog` |
| `MomentumFactor.scala` | 保留 `Factor` trait；`score` 委托 `FactorCatalog` + `ExprEval`（或标记 thin wrapper，与 `FactorExpr` 数值一致） |
| `SelectionRunner.scala` | scan 因子来自 `StrategySpec` / 参数，经 `FactorCatalog`（若本迭代 Spec 未接完，至少与 `rankExpr` 同路径） |

### 5.4 回调层（不变签名，实现统一）

- `M.rank(ctx, FactorId.Momentum, lookback)` → 内部 `FactorCatalog` + 当日横截面
- `M.rankExpr(ctx, "momentum", lookback)` → 同上
- 脚本仍写 `M.rank`；不强制改 `momentum_top10.sc`

---

## 6. 返回类型

```scala
final case class HistoryRow(date, instrument, values: Map[String, Double])
final case class HistoryPanel(rows, groupedByInstrument)

final case class FeatureRow(date, instrument, features: Map[String, Double])
final case class FeaturePanel(rows, groupedByInstrument)
// features 键：close_0 / momentum_20 等
```

---

## 7. 文件

| 文件 | 改动 |
|------|------|
| `sdk/FactorCatalog.scala` | **新建** — id → FactorExpr |
| `sdk/DDataHub.scala` | **新建** — bind + bulk 读 |
| `sdk/DFeatureParser.scala` | **新建** — `{field}_{lag}` 解析 |
| `sdk/DFactorValues.scala` | **新建** — bulk 因子面板 |
| `sdk/SdkData.scala` | bulk 方法入口 |
| `sdk/SdkTypes.scala` | `Market`、Panel 类型 |
| `sdk/ExprEvalSelection.scala` | 接 `FactorCatalog` |
| `sdk/PortfolioSdkRank.scala` | 接 `FactorCatalog` |
| `selection/MomentumFactor.scala` | 与 `FactorExpr` 数值对齐 |
| `selection/SelectionRunner.scala` | bind + 因子路径统一 |
| `sdk/SdkRegistry.scala` / `SdkTool.scala` | 文档 + bigquantMap |
| `sdk/StrategySdkRunner.scala` | bind |
| `test/StrategySdkDIntegration.scala` | D bulk + 因子一致性 |

---

## 8. SdkRegistry

```json
"D": {
  "runtime": ["instruments(ctx)", "tradingDay", "current", "history", "currentTime"],
  "bulk": ["tradingDays", "instruments", "historyData", "features", "factorValues"],
  "featureSyntax": "{open|high|low|close|volume}_{0..120}",
  "factorSyntax": "factorValues(factorId, lookback) — momentum|return",
  "reserved": ["financialStatements"]
}
```

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| features vs factorValues | `close_7` 是原始价滞后；`momentum_20` 是收益率计算因子 |
| lag 是交易日 | `close_7` 非自然日 |
| momentum vs return v1 | 表达式相同；区分在 id/文档，后续可拆 |
| MomentumFactor 勿删 | 实现改为委托 `FactorExpr`，禁止删类简化 |
| 回调 vs bulk | 同一 factorId+lookback 在 asOf 日，`M.rankExpr` topK 与 `D.factorValues` 排序一致 |
| 保留设计 API | 勿实现半成品；未做的一律 `Left` 或文档-only |

---

## 10. 测试

单文件 `StrategySdkDIntegration.scala`：

1. `tradingDays` 单调非空
2. `historyData` close 与 `DataHub.bars` 一致
3. `features(close_0, close_1)` 滞后关系正确
4. **`factorValues(momentum, 20)` 与 `MomentumFactor(20).score` 同 symbol、同 asOf 一致**
5. **`M.rankExpr` 与 `D.factorValues` 同一日 top1 symbol 一致**（小样本 feeds）
6. 非法 `foo_0` / 非法 factorId → Left
7. `SdkRegistry` 含 `factorValues` 与 `factorSyntax`

---

## 11. 后续（不在本迭代）

- `SelectionRunner` 完全读 `StrategySpec.factorId`（UC2 贯通，可紧跟本迭代）
- 预计算因子表接入 `D.features` 列名空间
- `D.financial_statements` 实现
- minute / 扩展 field / 多 market
