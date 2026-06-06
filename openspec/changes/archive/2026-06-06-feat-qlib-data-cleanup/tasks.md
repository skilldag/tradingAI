# Tasks: feat-qlib-data-cleanup

## T1: 符号工具与 Qlib 解耦
- [x] 新增 `crquant/data/AShareSymbols.scala`（从 `TushareSymbols` 迁 `toTsCode` 等）
- [x] `QlibImporter` 改引 `AShareSymbols`
- [x] 删除 `crquant/data/tushare/` 整目录

## T2: 删除在线拉数后端
- [x] 删除 `crquant/data/job/` 整目录
- [x] 删除 `crquant/data/aktools/` 整目录
- [x] 删除 `ui/DataJobStreamHandler.scala`
- [x] `LocalUiServer`：移除 DataJob init 与 4 个 download/job 路由
- [x] `UiBackend`：精简 `stateJson`；删 `startDownload`/`cancelDownload`/`jobsList`

## T3: Actions 与 Agent
- [x] `PendingAction`：删 `FetchQfq`
- [x] `QuantActions`：删 `fetchQfq` 分支；加 `importQlibWatchlist`
- [x] `CrquantTools`：`ProposeFetchTool` → `ImportQlibTool`
- [x] 更新 Agent system prompt

## T4: UC1 UI
- [x] `index.html`：删拉数按钮、SSE download、jobHistory、Tushare 提示
- [x] 加「从 Qlib 导入 watchlist」按钮 + `/data` 链接
- [x] 删 `scripts/ui/index.html`

## T5: Examples 与脚本
- [x] 删 `FetchTushareQfq.scala`、`FetchTushareCsv.scala`、`FetchDailyCsv.scala`
- [x] 删 Tushare/东财/AKTools 相关 `scripts/*`
- [x] `crquant-menu.sh`：Qlib 导入 + `make run`

## T6: 文档与 OpenSpec
- [x] 更新 `README.md`、`docs/USAGE-zh.md`、`todo.md`
- [x] 删 `T-1-DataJob.md`
- [x] 更新 `openspec/specs/crquant.md`
- [x] `openspec archive feat-aktools-csv-cache`（已 archive）

## T7: 验证
- [x] `mill crquant.compile`
- [x] `mill crquant.test` 全绿（338）
- [x] 手动：`make run` → UC1 导入 + `/data` 覆盖表正常
