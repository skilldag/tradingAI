# M 衍生/连接 + T.plot 对齐（BigQuant 研究链补全）

**目标**：补 BigQuant 研究管道中与 crquant 主路径相关的 3 项：`M.derived_feature_extractor`、`M.join`、`T.plot`。

**依赖**：D/M bulk（`FeaturePanel` · `FactorExpr` · `ModuleData`）、R8 `T.log`、`ResearchStore` 曲线模型。

**非目标（保留设计）**：labeler、transform、stock_ranker/RF/SGD、`M.cached`、完整 bigexpr 函数库。

---

## 1. 与 BigQuant 差距（本 spec 范围）

| BigQuant | crquant 现状 | 本 spec |
|----------|--------------|---------|
| `M.derived_feature_extractor.v2` | 比值仅在 `generalFeatureExtractor` | **`M.derivedFeatureExtractor`** 独立模块 |
| `M.join` | 无 | **`M.join`** |
| `T.plot` | 文档「未实现」 | **`T.plot`** 写 plot JSON |

---

## 2. M.derivedFeatureExtractor

### 2.1 语义（对齐 [derived_feature_extractor](https://bigquant.com/doc/module_derived_feature_extractor.html)）

- **输入**：已有 `FeaturePanel`（通常来自 `M.generalFeatureExtractor` / `D.features`）
- **输出**：新 `FeaturePanel`（原列 + 衍生列），包在 `ModuleData` 内
- **不是**全平台 bigexpr；v1 白名单表达式

### 2.2 API

```scala
def derivedFeatureExtractor(
    inputData: FeaturePanel,
    features: Seq[String],   // 列名或表达式
): Either[String, ModuleData[FeaturePanel]]
```

### 2.3 表达式 v1 白名单

| 形态 | 示例 | 行为 |
|------|------|------|
| 列引用 | `close_0`, `momentum_20` | 输入 panel 已有列，透传或别名 |
| 四则 | `close_5/close_0`, `a - b` | 按 `(date, instrument)` 行内计算 |
| 横截面 rank | `rank(close_10/close_0)` | **同一 date** 全 instrument 排序，输出名次或 [0,1] 分位 |

**解析**：`MDerivedExprParser` → `DerivedExpr` AST（`ColRef` · `BinOp` · `Rank`）。

**不含 v1**：`shift`/`ts_*` 时序函数、`user_functions`、跨表引用。

### 2.4 实现要点

```text
FeaturePanel rows
       ↓
按 date 分组（rank 需要）
       ↓
每行 eval 非 rank 子树 → 写入 features 新列（列名 = 表达式规范化串）
rank 子树 → 当日截面 rank（与 M.rankCrossSection 一致：高分在前）
       ↓
合并回原行 → FeaturePanel
```

**易错**：`rank` 只对**同一交易日**截面；NaN 不参与排序。

---

## 3. M.join

### 3.1 语义（对齐 [M.join](https://bigquant.com/doc/module_join.html) 最简形态）

按主键合并两个面板，列 union。

### 3.2 API

```scala
def join(
    left: FeaturePanel,
    right: FeaturePanel,
    on: Seq[String] = Seq("date", "instrument"),
): Either[String, ModuleData[FeaturePanel]]

def join(
    left: HistoryPanel,
    right: HistoryPanel,
    on: Seq[String] = Seq("date", "instrument"),
): Either[String, ModuleData[HistoryPanel]]
```

### 3.3 规则

- 主键默认 `(date, instrument)`；`on` 仅支持 `date` / `instrument` 组合
- **inner join**：两侧都有键才输出行
- 列冲突（同名 feature/value 键）→ `Left("column conflict: xxx")`，不 silent overwrite
- 输出列 = left 列 ++ right 列（无冲突时）

---

## 4. T.plot

### 4.1 语义

BigQuant `T.plot` 在 notebook 出图；crquant **无 notebook**，v1：

- 策略脚本调用 `T.plot` → 写 **plot JSON 文件** + `T.log` 提示路径
- 与 UI `equity-chart.js` / `ResearchStore` 曲线格式**可共用** dates + values 数组

### 4.2 API

```scala
def plot(
    ctx: StrategyContext,
    title: String,
    dates: Seq[LocalDate],
    values: Seq[Double],
    series: String = "series",
): Either[String, Path]

def plotEquity(ctx: StrategyContext, dates: Seq[LocalDate], equity: Seq[Double]): Either[String, Path]
  // 等价 plot(..., series = "equity")
```

### 4.3 存储

```text
data/strategies/plots/{strategyId}/{timestamp}.json
```

```json
{
  "title": "...",
  "series": [{"name":"equity","dates":["20240601"],"values":[1.0]}],
  "createdAt": "..."
}
```

- 需要 `PortfolioStrategyContext` 已 `setDataRoot`（回测 Runner 会设置）
- 未配置 dataRoot → `Left`
- **不**嵌入 matplotlib；UI 后续可读 JSON 渲染（与 `EquityCurveArtifact` 字段对齐即可）

### 4.4 与 ResearchStore 关系

- 回测结束曲线仍走 `ResearchStore`（不变）
- `T.plot` = 策略**运行中**调试/中间序列；可选后续 UI Tab 读 `plots/`

---

## 5. 文件

| 文件 | 职责 |
|------|------|
| `sdk/MDerivedExprParser.scala` | 表达式解析 |
| `sdk/MDerivedEval.scala` | 行内 + 截面 rank 求值 |
| `sdk/MJoin.scala` | join 实现 |
| `sdk/MResearch.scala` | 追加 `derivedFeatureExtractor` |
| `sdk/SdkModule.scala` | `M.derivedFeatureExtractor` · `M.join` 入口 |
| `sdk/PlotArtifact.scala` | plot JSON 模型 + 写盘 |
| `sdk/SdkTool.scala` | `T.plot` 实现 + bigquantMap |
| `sdk/SdkRegistry.scala` | M bulk / T methods 文档 |
| `test/StrategySdkM2Integration.scala` | 单文件集成测 |

---

## 6. 研究链示例（BigQuant 风格 → crquant）

```scala
import crquant.sdk._

val n1 = M.generalFeatureExtractor(syms, start, end, Seq("close_0", "close_10", "close_20")).getOrElse(???)
val n2 = M.derivedFeatureExtractor(n1.data, Seq("close_10/close_0", "rank(close_10/close_0)")).getOrElse(???)
val n3 = M.filter(n2.data, "close_0 > 0").getOrElse(???)
// 若另有 panel n1b：
// val n4 = M.join(n3.data, n1b.data).getOrElse(???)
val top = M.rankCrossSection(n3.data, asOf, "rank(close_10/close_0)", topK = 10)

// handleBar 内
T.plotEquity(ctx, equityDates, equityValues)
```

---

## 7. 测试

`StrategySdkM2Integration` 单测函数：

1. `derivedFeatureExtractor` 生成 `close_10/close_0` 与 `rank(...)` 列
2. 同一 date `rank` 列与 `M.rankCrossSection` top 顺序一致
3. `join` 两 panel 列合并；冲突列 → Left
4. `T.plot` 写 JSON 文件存在且可解析
5. `SdkRegistry` 含 `derivedFeatureExtractor` · `join` · `T.plot`

---

## 8. 保留设计（仍不做）

- `M.fast_auto_labeler` / `M.advanced_auto_labeler`
- `M.transform` / `M.user_feature_extractor`
- `M.stock_ranker_*` / RF / SGD
- `M.cached` / `M.multi_strategy_analysis`
- 浏览器内嵌渲染 `T.plot`（仅写 JSON v1）

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| derived 输入须先有 lag 列 | 先 `generalFeatureExtractor`，再 derived |
| rank 列名 | 用表达式原文作列名（小写规范化） |
| join 列冲突 | 必须 Left，避免静默覆盖 |
| T.plot 路径 | 仅回测/Runner 绑定了 dataRoot 后可用 |
| 表达式引擎 | v1 ≠ BigQuant 全量；文档标注白名单 |
