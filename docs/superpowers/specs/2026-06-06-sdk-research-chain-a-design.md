# SDK 研究链 A：transform · 表达式 v2 · cached

**目标**：补 BigQuant prepare 链剩余三块——[`M.transform.v2`](https://bigquant.com/doc/module_transform.html)、衍生表达式增强、[`M.cached`](https://bigquant.com/doc/module_and_api_overview.html) 式模块缓存。

**依赖**：`FeaturePanel` / `ModuleData`、D/M bulk（general/derived/filter/join）、`FactorExpr`。

**用户决策**：方案 **A**（SDK 研究链优先，不做 ML labeler/ranker）。

---

## 1. 本迭代交付 vs 保留设计

### 1.1 本迭代交付

| 模块 | crquant API |
|------|-------------|
| **M.transform** | `M.transform(panel, TransformConfig)` |
| **表达式 v2** | `derivedFeatureExtractor` 增强 + `M.shift` 列 |
| **M.cached** | `M.cached(key, compute)` 文件缓存 |
| **M.userFeatureExtractor** | v1 白名单命名函数（非脚本 UDF） |

### 1.2 保留设计（文档占位，本迭代不实现）

- `M.fast_auto_labeler` / `M.advanced_auto_labeler`
- `M.stock_ranker_*` / RF / SGD
- `astype int32` 全列整数化（transform v2 可选）
- 脚本内注册任意 Scala UDF
- `M.multi_strategy_analysis` / `D.financial_statements`

---

## 2. 三种实现方案（已选 B）

| 方案 | 做法 | 取舍 |
|------|------|------|
| A | transform 仅 clip + dropNull | 太薄 |
| **B（推荐）** | transform + 列规则 + cached + shift 表达式 | 平衡 |
| C | 统一 bigexpr 引擎一次做完 | 范围过大 |

**采用方案 B**。

---

## 3. M.transform

### 3.1 API

```scala
final case class TransformConfig(
    dropNull: Boolean = false,
    clipLower: Option[Double] = None,
    clipUpper: Option[Double] = None,
    columnRules: Seq[ColumnTransformRule] = Seq.empty,
    exceptColumns: Set[String] = Set("date", "instrument"), // 元数据列跳过
)

sealed trait ColumnTransformRule
object ColumnTransformRule:
  /** 列名正则，如 "^close_\\d+$" */
  final case class Regex(pattern: String, op: TransformOp) extends ColumnTransformRule
  /** 精确列名 */
  final case class Column(name: String, op: TransformOp) extends ColumnTransformRule

enum TransformOp:
  case Scale(factor: Double)      // x * factor，对齐 BigQuant close*100
  case Log                        // log(max(x, 1e-12))
  case Identity

def transform(
    data: FeaturePanel,
    config: TransformConfig,
): Either[String, ModuleData[FeaturePanel]]
```

### 3.2 语义

1. 对每行 `FeatureRow.features` 中**非 except** 列，按 `columnRules` **依序**匹配第一条规则并应用 `TransformOp`
2. 无规则匹配 → 值不变
3. `clipLower` / `clipUpper`：`value = max/min` 裁剪
4. `dropNull=true`：任一 feature 列 NaN → 丢弃该行
5. 返回 `ModuleData[FeaturePanel]`

### 3.3 预设（T 侧文档，非 BigQuant T 依赖）

```scala
object T:
  def stockRankerDefaultRules: Seq[ColumnTransformRule]  // close_* → Scale(100) 等子集
```

v1 只实现 **Scale / Log / Identity** 三种 op；stockranker 整包 transforms 不全 port。

---

## 4. 表达式 v2

### 4.1 derived 增强

在现有 `MDerivedExprParser` 上扩展：

| 新增 | 示例 | 行为 |
|------|------|------|
| `shift(col, n)` | `shift(close_0, 5)` | 同 instrument 按 date 排序，列值滞后 n 行 |
| 字面量 | `close_0 * 100` | 常数乘除 |
| 括号 | `(close_5/close_0)` | 分组（v1 无嵌套 rank 内复杂式限深 8） |

`rank(expr)` 语义不变（inner 值供 rankCrossSection）。

### 4.2 M.shift 便捷 API

```scala
def shift(
    panel: FeaturePanel,
    column: String,
    periods: Int,
    outputColumn: Option[String] = None,
): Either[String, ModuleData[FeaturePanel]]
```

等价于 `derivedFeatureExtractor(panel, Seq("shift(col,n)"))` 的单列快捷方式。

### 4.3 与 FactorExpr 关系

- **面板表达式**（MDerived*）：研究 bulk，输出 `FeaturePanel`
- **FactorExpr**：`D.factorValues` / `M.rankExpr` 横截面因子
- v2 **不**合并两套 AST；仅在 `FactorCatalog` 增加可选列引用（后续）

---

## 5. M.userFeatureExtractor（v1 白名单）

BigQuant 允许 `user_functions` 字典；crquant v1 **不在 .sc 注册 UDF**。

```scala
object MUserFeatures:
  val builtIn: Map[String, Map[String, Double] => Option[Double]]

def userFeatureExtractor(
    inputData: FeaturePanel,
    features: Seq[String],   // 内置名：zscore_close_0, demean_close_0
): Either[String, ModuleData[FeaturePanel]]
```

**内置 v1（2 个）**：

- `zscore_{col}`：截面 zscore（同 date 标准化）
- `demean_{col}`：截面减均值

脚本写 feature 名即可；扩展内置表 = 加条目，非 UDF。

---

## 6. M.cached

### 6.1 API

```scala
object Mcached:
  /** namespace 如 "generalFeatureExtractor" */
  def apply[A](
      namespace: String,
      params: Map[String, String],
  )(compute: => Either[String, ModuleData[A]]): Either[String, ModuleData[A]]
```

### 6.2 存储

```text
data/sdk-cache/{namespace}/{sha256(params)}.json
```

- `params` 稳定排序后 JSON → SHA256
- 命中：反序列化 `FeaturePanel`（或 `HistoryPanel` 后续）
- 未命中：执行 `compute`，成功则写盘
- 无 dataRoot / 无 bind → **跳过缓存**，直接 compute（测试友好）

### 6.3 包装入口（便捷）

```scala
M.cachedGeneralFeatureExtractor(...)  // 内部 Mcached.apply
M.cachedDerivedFeatureExtractor(...)
```

脚本可显式 `M.cached("gfe", params) { M.generalFeatureExtractor(...) }`。

---

## 7. 研究链（BigQuant prepare 对齐）

```scala
val n1 = M.cachedGeneralFeatureExtractor(syms, start, end, feats).getOrElse(???)
val n2 = M.derivedFeatureExtractor(n1.data, Seq("shift(close_0,5)", "rank(close_10/close_0)")).getOrElse(???)
val n3 = M.transform(n2.data, TransformConfig(
  dropNull = true,
  clipLower = Some(0),
  columnRules = T.stockRankerDefaultRules,
)).getOrElse(???)
val n4 = M.filter(n3.data, "close_0 > 0").getOrElse(???)
```

---

## 8. 文件

| 文件 | 职责 |
|------|------|
| `sdk/TransformConfig.scala` | config + ColumnTransformRule |
| `sdk/MTransform.scala` | transform 实现 |
| `sdk/MDerivedExprParser.scala` | shift / 字面量 / 括号 |
| `sdk/MDerivedEval.scala` | shift 按 instrument 分组 |
| `sdk/MUserFeatures.scala` | zscore / demean |
| `sdk/Mcached.scala` | 文件缓存 + JSON codec |
| `sdk/FeaturePanelCodec.scala` | Panel 序列化 |
| `sdk/MResearch.scala` / `SdkModule.scala` | 入口 |
| `sdk/SdkTool.scala` / `SdkRegistry.scala` | 文档 |
| `test/StrategySdkM3Integration.scala` | 集成测 |

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| transform 规则顺序 | 与 BigQuant 相同，**第一条匹配**生效 |
| shift 边界 | 滞后不足 → NaN，配合 dropNull |
| cached params | 必须包含 instruments/start/end/features 等全部输入 |
| userFeature | v1 无脚本 UDF，仅内置名 |
| exceptColumns | date/instrument 不在 FeatureRow.features 内，规则只作用于 feature 键 |

---

## 10. 测试

`StrategySdkM3Integration` 单测：

1. `transform` Scale(100) 改变 close_0 量级
2. `dropNull` 去掉含 NaN 行
3. `shift(close_0, 1)` 与手工 lag 一致
4. `M.cached` 第二次调用读 cache（同 params 无 recompute 标记）
5. `userFeatureExtractor` zscore 同 date 均值≈0
6. `SdkRegistry` 含 transform / cached / shift 文档

---

## 11. 后续（非本 spec）

- S4–S5 研究页、UC2↔Spec、T.plot UI（方案 B Track 1）
- ML labeler / stock_ranker（独立 spec，默认不做）
