# Tasks: feat-qlib-direct-read

## T1: 存储与配置层
- [x] 新增 `data/config/DataConfig.scala`（`config.json` + `QLIB_DATA_ROOT`）
- [x] 新增 `data/series/AlignedSeries.scala`
- [x] 新增 `data/provider/CalendarIndex.scala`（qlib calendar ↔ Instant）
- [x] 新增 `data/provider/FieldStore.scala` + `QlibFieldStore.scala`
- [x] `TradeCalendar` 支持从 `CalendarIndex` 加载

## T2: 算子层
- [x] 新增 `data/expr/FactorExpr.scala`（Field/Ref/Div/Sub/RollingMean/Return）
- [x] 新增 `data/expr/ExprEval.scala`（单标的 + RankCross）
- [ ] `MomentumFactor` 改用 `Return(Field("close"), n)`（仍用 TimeSeries，Expr 供 DataHub.evalCross）

## T3: DataHub 门面
- [x] 新增 `data/DataHub.scala`（`bars` / `loadMany` / `exists` / `evalCross`）
- [x] 集成测试 `DataHubIntegration`（assume 本地 qlib_bin）

## T4: 消费方迁移
- [x] `Universe`：`DataHub.exists` 替代 CSV 路径检查
- [x] `SelectionRunner` / `StockSelectionBacktest` / `MyCsvBacktest`：改 `DataHub.loadMany`
- [x] 删除 `DataCatalog` 引擎路径

## T5: 删除 CSV 热路径
- [x] 删除 `QlibImporter.scala`、`examples/ImportQlibData.scala`
- [x] 删除 `CsvBarStore.scala`
- [x] `DataCatalogSpec` → `DataConfigSpec`

## T6: UI / API / Agent
- [x] `DataDashboard`：去掉 import、CSV/manifest 统计；watchlist 直读 bin
- [x] `LocalUiServer`：删 `POST /api/data/import-qlib`
- [x] `index.html` / `data.html`：删导入按钮与说明
- [x] `QuantActions` / `CrquantTools`：删 import / 加 `watchlistCoverage`
- [x] `UiBackend`：`check_data` 替代 `import_qlib`

## T7: 文档与 OpenSpec
- [x] 更新 `README.md`、`openspec/specs/crquant.md`
- [x] 更新 `docs/USAGE-zh.md`、`todo.md`
- [ ] `openspec archive feat-qlib-direct-read`（完成后）

## T8: 验证
- [x] `mill crquant.test` 全绿
- [ ] 手动：`make run` → `/data` watchlist 覆盖正常；UC 回测/选股可跑
