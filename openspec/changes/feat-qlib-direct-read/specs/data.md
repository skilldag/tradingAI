# Spec 增量：数据层（替换 feat-qlib-data-cleanup 读路径）

## 数据源（新真值）

**唯一产品路径**：本地 Qlib bin 直读，无 CSV 热路径。

| 步骤 | 行为 |
|------|------|
| 配置 | `data/config.json` + `QLIB_DATA_ROOT`（默认 `~/Downloads/qlib_bin`） |
| 读取 | `DataHub.bars` / `loadMany` / `evalCross` ← `QlibFieldStore` |
| 因子 | `FactorExpr`（Ref / Return / RollingMean / RankCross） |
| UI | `/data` 总览 + watchlist 覆盖（无导入按钮） |

## 移除（本 change）

- `QlibImporter` → CSV
- `DataCatalog.loadSeries` / per-symbol `manifest.json`
- `CsvBarStore` 引擎路径
- API：`POST /api/data/import-qlib`
- Agent：`ImportQlibTool` / `importQlibWatchlist`
- UC1「从 Qlib 导入 watchlist」

## 保留 API

| 方法 | 路径 |
|------|------|
| GET | `/api/data/dashboard` |

## 错误处理

- Qlib 根目录不存在：dashboard `qlib.available=false`；`DataHub.bars` 明确异常
- symbol 不在 bin：`Universe.skipped`；选股跳过
- field 缺失：`FieldStore` 异常含 path
