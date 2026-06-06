# Design: Qlib 直读数据层

## 目标架构

```text
QLIB_DATA_ROOT (qlib_bin)
  features/{code}/{field}.day.bin
  calendars/day.txt
  instruments/*.txt
        │
        ▼
  QlibFieldStore ──► AlignedSeries
        │
        ▼
  CalendarIndex ──► TradeCalendar
        │
        ▼
  FactorExpr / ExprEval
        │
        ▼
  DataHub.bars / loadMany / evalCross
        │
        ├─► Cerebro / Indicators
        └─► SelectionRunner / CrossSectionRank
```

## 配置

```text
data/
  config.json       # schema_version=2, qlib_root
  universe/watchlist.txt
```

## 删除

| 组件 | 说明 |
|------|------|
| `QlibImporter` | bin→CSV 桥 |
| `CsvBarStore` 热路径 | 可选保留 export 工具 |
| `manifest.json` per-symbol | → `config.json` |
| `POST /api/data/import-qlib` | UI/Agent 导入 |
| `examples/ImportQlibData` | CLI 导入 |

## FactorExpr（B 档）

| 算子 | 用途 |
|------|------|
| `Field(n)` | 读 bin field |
| `Ref(e,n)` | shift（n>0 过去） |
| `Return(e,n)` | n 日收益率 |
| `RollingMean(e,w)` | 滚动均值 |
| `RankCross` | 横截面排名 |

## 测试

单集成测 `DataHubIntegration`：bars + evalCross momentum。

## 实施顺序

见 `tasks.md`；实现细节见 `docs/superpowers/plans/2026-06-05-qlib-data-provider.md`。
