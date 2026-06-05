# Qlib 直读数据层设计（去 CSV）

**目标**：参考 Qlib 分层，以 `qlib_bin` 为唯一原始存储；回测/选股/因子 **直读 bin**，去掉 CSV 热路径与 `QlibImporter` 导入步骤。

**决策**：方案 1（Provider + AlignedSeries + FactorExpr）；因子算子 **B 档**（Ref / Rank / Rolling / Return）；**一次性切换**，不做 CSV fallback。

**依赖**：[2026-06-05-stock-selection-design.md](./2026-06-05-stock-selection-design.md)（选股链路）、现有 `QlibBinReader` / `QlibDataIndex`

---

## 1. 非目标

- 引入 Python Qlib 运行时或表达式语法解析器
- 财务 PIT、行业分类、停牌 bin（本 spec 不包含，后续单独 spec）
- Parquet/SQLite 存储层
- CSV 作为引擎数据源（仅可选 `exportCsv` 调试）

---

## 2. 分层架构

```text
qlib_bin (QLIB_DATA_ROOT)
  features/{sh|sz|bj}{code}/{field}.day.bin
  calendars/day.txt
  instruments/*.txt
        │
        ▼
  QlibFieldStore          ← 存储层：按 symbol+field 读 bin
        │
        ▼
  CalendarIndex           ← 对齐层：calendar ↔ Instant ↔ 下标
        │
        ▼
  FactorExpr + ExprEval   ← 算子层：Ref / Rank / Rolling / Return
        │
        ├─► DataHub.bars(symbol) → TimeSeries → Cerebro / Indicators
        └─► DataHub.evalCross(expr, symbols, asOf) → Rank → SelectionRunner
```

**配置**（替代 per-symbol `manifest.json`）：

```text
data/
  config.json              # qlib_root、默认 fields（可选）
  universe/watchlist.txt   # 不变
```

```json
{
  "schema_version": 2,
  "qlib_root": "${QLIB_DATA_ROOT}",
  "calendar": "qlib"
}
```

`qlib_root` 解析顺序：`data/config.json` → 环境变量 `QLIB_DATA_ROOT` → `~/Downloads/qlib_bin`。

---

## 3. 核心模块（文件列表）

| 文件 | 职责 |
|------|------|
| `data/config/DataConfig.scala` | 读/写 `config.json`，解析 `qlibRoot` |
| `data/provider/FieldStore.scala` | trait：`loadField(symbol, field): AlignedSeries` |
| `data/provider/QlibFieldStore.scala` | 包装 `QlibBinReader.readField` + 日历对齐 |
| `data/provider/CalendarIndex.scala` | qlib `day.txt` ↔ `Instant`；`alignBars` |
| `data/series/AlignedSeries.scala` | symbol + field + times + values（NaN=缺失） |
| `data/expr/FactorExpr.scala` | sealed：Field / Ref / Div / Sub / RollingMean / Return |
| `data/expr/ExprEval.scala` | 单标的 `evalSeries`；横截面 `evalCross` + Rank |
| `data/DataHub.scala` | 门面：`bars`、`loadMany`、`evalCross`、`exists` |

**删除或废弃**：

| 文件/路径 | 处理 |
|-----------|------|
| `data/qlib/QlibImporter.scala` | 删除 |
| `data/store/CsvBarStore.scala` | 删除或仅留 `exportCsv` 工具 |
| `DataCatalog.loadSeries` / `manifest.json` per-symbol | 删除 |
| `DataLoader.loadCsv` 在回测/选股路径 | 删除调用 |
| `examples/ImportQlibData.scala` | 删除 |
| UI「从 Qlib 导入 watchlist」 | 删除 |

---

## 4. 算子（FactorExpr B 档）

| 算子 | 语义 | Qlib 近似 |
|------|------|-----------|
| `Field(name)` | 读 bin field | `$close` |
| `Ref(e, n)` | n>0 向过去 shift；n<0 向未来 | `Ref($close, n)` |
| `Div(a,b)` / `Sub(a,b)` | 逐元素 | `$a/$b` |
| `RollingMean(e, w)` | 滚动均值 | `Mean($close, w)` |
| `Return(e, n)` | `e/Ref(e,n)-1` | 收益率 / 标签 |
| `RankCross(values)` | 横截面百分位 rank | `Rank(...)` |

**MomentumFactor 迁移**：

```scala
// 旧：bars 手算 close 比值
// 新：
Return(Field("close"), lookbackDays)
```

---

## 5. 数据流

### 5.1 单标的回测

```text
DataHub.bars("600519")
  → QlibFieldStore: open/high/low/close/volume
  → CalendarIndex → Vector[Bar] → TimeSeries → Cerebro
```

### 5.2 横截面选股

```text
DataHub.evalCross(Return(Field("close"), 20), watchlist, asOf)
  → 每只 evalSeries → RankCross → topK
```

### 5.3 扩展 field

`Field("factor")` / `Field("vwap")` 直接读 bin，无需导入。

### 5.4 日历

`TradeCalendar` 改为从 `qlib_bin/calendars/day.txt` 加载（经 `CalendarIndex`），删除对 `data/calendar/*.csv` 的依赖。

---

## 6. Universe / 覆盖检查

```scala
// 旧：Files.exists(cat.resolvePath(sym, Qfq))
// 新：DataHub.exists(sym)  // QlibSymbols.exists + field 可读
```

`Universe.load`：`skipped` = watchlist 中 bin 不存在的代码。

---

## 7. UI（/data）

| 变更 | 说明 |
|------|------|
| 删除 | 「从 Qlib 导入」按钮、`qfqCsvFiles`、`manifestEntries` |
| 保留 | Qlib 类别总览、watchlist 表格 |
| 改列 | Qlib 有/无、K 线区间、末收（直读 bin meta） |
| 说明 | 「引擎直读 qlib_bin，无需导入 CSV」 |

API：`POST /api/data/import-qlib` 删除；`GET /api/data/dashboard` 返回 `config.qlibRoot`、`watchlist` 覆盖。

---

## 8. Agent / Actions

- 删除 `QuantActions.importQlib` / `ImportQlibTool` / pending 相关
- 数据准备 UC1：改为「检查 watchlist 在 qlib 覆盖」+ 链接 `/data`

---

## 9. 错误处理

| 场景 | 行为 |
|------|------|
| qlib 根目录不存在 | Dashboard `available=false`；`DataHub.bars` 抛明确异常 |
| symbol 不在 bin | `Universe.skipped`；选股跳过 |
| field 文件缺失 | `FieldStore` 异常含 path |
| NaN bar | 与现逻辑：构建 Bar 时跳过全 NaN 行 |

---

## 10. 测试

单集成测试 `DataHubIntegration`（assume 本地 `~/Downloads/qlib_bin`）：

1. `DataHub.bars("600519")` 非空，OHLC>0
2. `evalCross(Return(Field("close"), 5), Seq("600519","000001"), asOf)` 返回 2 项排名

---

## 11. 易错点

- **Ref 方向**：与 Qlib 一致，正 n = 过去，负 n = 未来；文档与命名写死，单测覆盖。
- **价格含义**：qlib close 为后复权归一化（首日=1.0），横截面比较仍有效；勿与 raw 价混比。
- **calendar 对齐**：不同 symbol `refStart` 不同，`AlignedSeries.times` 必须用 calendar 展开，不能假设等长下标即同日。
- **一次性切**：删 CSV 路径后旧 `data/daily/qfq/` 不再使用；文档与 README 同步更新。

---

## 12. 样例用法（目标 API）

```scala
val hub = DataHub.load()  // 读 config + QLIB_DATA_ROOT

// 回测
val ts = hub.bars("600519")
Cerebro.run(ts, SmaCross(5, 20, 100))

// 选股
val asOf = ts.bars.last.time
val ranked = hub.evalCross(Return(Field("close"), 20), watchlist, asOf)
```
