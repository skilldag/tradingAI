# Design: Qlib 主路径数据清理

## 目标架构

```text
qlib_bin (QLIB_DATA_ROOT)
    → QlibImporter
    → data/daily/qfq/{symbol}.csv + manifest.json
    → DataCatalog.loadSeries → 选股 / 回测 / UC

UI:
  UC1「准备数据」= 覆盖检查 + 跳转 /data 或内嵌「从 Qlib 导入」
  /data = DataDashboard（保留）
```

## 删除清单

### Scala 源码

| 目录/文件 | 说明 |
|-----------|------|
| `crquant/data/job/` | DataJob 全包（~10 文件） |
| `crquant/data/aktools/` | AKTools 全包 |
| `crquant/data/tushare/` | 除符号工具外全删；`TushareSymbols` 迁至 `data/AShareSymbols.scala` |
| `examples/FetchTushareQfq.scala` | |
| `examples/FetchTushareCsv.scala` | |
| `examples/FetchDailyCsv.scala` | |
| `ui/DataJobStreamHandler.scala` | |

### API（LocalUiServer）

删除：`/api/data/download`、`/api/data/job/cancel`、`/api/data/job/stream`、`/api/data/jobs`  
保留：`/api/data/dashboard`、`/api/data/import-qlib`

### UI（index.html）

- 删：②拉单票、③后台拉全部、取消下载、`downloadJob` SSE 轮询、`jobHistory`、Tushare token 提示
- 加：UC1 主按钮「从 Qlib 导入 watchlist」（调 `POST /api/data/import-qlib`）+ 链接 `/data`
- 删：`scripts/ui/index.html`（陈旧副本）

### Agent / Actions

- 删 `PendingKind.FetchQfq`、`QuantActions.fetchQfq`
- `ProposeFetchTool` → `ProposeImportQlibTool`：触发 import（或返回缺口列表，无需 pending）
- `UiBackend.runAction`：删 `fetch` / `fetch_all_qfq` / `cancel_download`
- `stateJson`：删 `downloadJob`、`jobHistory`、`notifications`（DataJob 专用）

### 脚本

删除：`fetch-tushare*.sh`、`fetch-watchlist-qfq.sh`、`fetch-daily-curl.sh`、`fetch_daily_curl.py`、`start-aktools.sh`、`run_aktools_no_proxy.py`、`test-eastmoney.sh`、`test_akshare_once.py`、`test_curl_cffi_once.py`、`requirements-fetch.txt`

保留：`template-watchlist.txt`、`migrate-data-layout.sh`（标注一次性）、`crquant-menu.sh`（改菜单项）

### 文档 / OpenSpec

- 删或标 legacy：`T-1-DataJob.md`、`docs/superpowers/specs/2026-06-04-data-download-task-design.md` 等 Tushare/东财主路径文档
- 归档：`openspec/changes/feat-aktools-csv-cache/`
- 更新：`README.md`、`USAGE-zh.md`、`todo.md`、`openspec/specs/crquant.md`

## UC1 收敛后交互

```text
① 初始化股票池（保留，pending 确认）
② 从 Qlib 导入 watchlist（POST import-qlib，同步返回 imported/failed）
表格：代码 | qfq(CSV) | manifest 来源
缺口：failed 列表 + 提示检查 QLIB_DATA_ROOT
```

## 测试

- 保留：`DataDashboardIntegration`
- 更新：依赖 `FetchQfq` / DataJob 的集成测（若有）
- 新增（可选）：`ImportQlib` 经 `QuantActions` 或 API 的单测
- 全量：`mill crquant.test` 绿

## 实施顺序（tasks 对应）

1. `AShareSymbols` 提取 + `QlibImporter` 改引用  
2. 删 job/aktools/tushare fetcher + examples  
3. 删 API handler + `LocalUiServer` 路由  
4. UC1 UI + `UiBackend` + Agent tools  
5. 脚本与文档  
6. 更新 `openspec/specs/crquant.md` + archive 旧 change  
