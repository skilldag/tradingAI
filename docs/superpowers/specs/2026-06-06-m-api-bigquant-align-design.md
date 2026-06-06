# M API BigQuant 对齐（回调 + 研究 bulk）

**目标**：`object M` 与 [BigQuant 模块和API概览](https://bigquant.com/doc/module_and_api_overview.html) / [M.trade](https://bigquant.com/doc/module_trade.html) 对齐；保留 R8 回调 API，新增研究 bulk 模块（对接已完成的 D bulk）。

**依赖**：D API 对齐（`D.features` / `D.factorValues`）、R8 `M.trade` / `M.rank`。

---

## 1. 本迭代交付 vs 保留设计

### 1.1 本迭代交付

| 类别 | 内容 |
|------|------|
| **M.portfolio** | `cash` / `totalValue` / `position` / `positions` — 对齐 `context.portfolio` |
| **M.generalFeatureExtractor** | 对齐 `M.general_feature_extractor.v6` 子集 |
| **M.filter** | 对齐 `M.filter.v3` 简单表达式 |
| **M.rankCrossSection** | 面板横截面排序（研究/scan） |
| **ModuleData** | 对齐 BigQuant 模块 `.data` 返回 |
| 文档 | `SdkRegistry` / `bigquantMap` |

### 1.2 保留设计（本迭代不做）

- `M.trade.v3` 全参数面（已有 `M.run.backtest` + lifecycle）
- `M.derived_feature_extractor` 自由 bigexpr
- `M.transform` / `M.join` / `M.stock_ranker_*` / `M.cached`
- `M.multi_strategy_analysis`
- `data.can_trade` / `set_commission`（用 `ctx.config.commission`）

---

## 2. 双层结构

```text
M 回调层（已有）
  rank · rankExpr · trade.* · loadWeights · cash/totalValue/position
  + portfolio.*  ← 新增分组

M 研究 bulk 层（新增）
  generalFeatureExtractor → D.features + D.factorValues + 简单比值列
  filter → FeaturePanel / HistoryPanel
  rankCrossSection → RankResult
```

BigQuant 对照：

| BigQuant | crquant |
|----------|---------|
| `context.portfolio` | `M.portfolio.*(ctx)` |
| `M.general_feature_extractor.v6` | `M.generalFeatureExtractor` |
| `M.filter.v3` | `M.filter` |
| 横截面 rank | `M.rankCrossSection` |
| `M.trade.v3` | `M.run.backtest` + `StrategyLifecycle` |
| `handle_data` | `handleBar` |

---

## 3. API

### 3.1 M.portfolio

```scala
object portfolio:
  def cash(ctx: StrategyContext): Double
  def totalValue(ctx: StrategyContext): Double
  def position(ctx: StrategyContext, symbol: Symbol): Option[Position]
  def positions(ctx: StrategyContext): Map[Symbol, Position]
```

顶层 `M.cash` 等**保留**。

### 3.2 ModuleData

```scala
final case class ModuleData[A](data: A)
```

### 3.3 generalFeatureExtractor

```scala
def generalFeatureExtractor(
    instruments: Seq[Symbol],
    startDate: LocalDate,
    endDate: LocalDate,
    features: Seq[String],
    lookback: Int = 20,   // 计算因子默认 lookback
): Either[String, ModuleData[FeaturePanel]]
```

**features 白名单 v1**：

| 形态 | 示例 | 实现 |
|------|------|------|
| 滞后 field | `close_0`, `volume_5` | `D.features` |
| 计算因子 | `momentum`, `return` | `D.factorValues(..., lookback)` → 列 `momentum_20` |
| 比值 | `close_5/close_0` | 从 lag 列相除生成 |

### 3.4 filter

```scala
def filter(panel: FeaturePanel, expr: String): Either[String, ModuleData[FeaturePanel]]
def filter(panel: HistoryPanel, expr: String): Either[String, ModuleData[HistoryPanel]]
```

**expr v1**：`field op num` 与 `and` 组合；`date` 比较；未知 → Left。

### 3.5 rankCrossSection

```scala
def rankCrossSection(
    panel: FeaturePanel,
    date: LocalDate,
    featureCol: String,
    topK: Int,
): RankResult
```

---

## 4. 易错点

| 点 | 说明 |
|----|------|
| D 须 bind | bulk M 方法依赖 `DataHub.bound` |
| generalFeatureExtractor 非 v6 全功能 | 不支持 model_id、before_start_days |
| filter 非 pandas query 全语法 | v1 白名单 |
| portfolio vs account | 同一 `AccountApi` 数据源 |

---

## 5. 测试

`StrategySdkMIntegration`：portfolio 字段；generalFeatureExtractor 含 `close_0` 与 `close_5/close_0`；filter；rankCrossSection 与 `M.rankExpr` top1 一致。
