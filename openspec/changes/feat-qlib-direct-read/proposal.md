# Proposal: Qlib 直读（去 CSV）

## 为什么

当前路径 `qlib_bin → QlibImporter → CSV + manifest → DataCatalog.loadCsv` 存在：

- **重复存储**：6103 只 bin 已齐全，watchlist 再拷一份 CSV
- **语义混乱**：UI 上 qfq CSV / manifest / 字段数均为 10，易被误解为全库覆盖
- **与 Qlib 不一致**：Qlib 引擎直读 bin，CSV 仅是 dump 输入格式

## 决策

**方案 1（已批准）**：参考 Qlib 分层，一次性切换：

```text
qlib_bin → QlibFieldStore → FactorExpr → DataHub → 回测/选股
```

- 算子 **B 档**：Field / Ref / Div / Sub / RollingMean / Return / RankCross
- 配置 `data/config.json` 替代 per-symbol `manifest.json`
- **不做** CSV fallback

## 范围

- 新增：`DataConfig`、`QlibFieldStore`、`CalendarIndex`、`AlignedSeries`、`FactorExpr`、`ExprEval`、`DataHub`
- 迁移：`Universe`、`SelectionRunner`、`MyCsvBacktest`、examples、UI `/data`
- 删除：`QlibImporter`、`CsvBarStore`（热路径）、`POST /api/data/import-qlib`、`ImportQlibTool`

## 非范围

- Python Qlib 运行时
- 财务 PIT、行业、停牌 bin
- Parquet/SQLite

## 风险

- 旧 `data/daily/qfq/` 不再使用 → README/文档明确迁移
- Ref 方向须与 Qlib 一致 → 单测覆盖

## 设计文档

- [docs/superpowers/specs/2026-06-05-qlib-data-provider-design.md](../../../docs/superpowers/specs/2026-06-05-qlib-data-provider-design.md)
