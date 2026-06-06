# Proposal: Qlib 主路径数据清理

## 为什么

已采用 `~/Downloads/qlib_bin`（或 `QLIB_DATA_ROOT`）作为日线数据源，经 `QlibImporter` 写入 `data/daily/qfq/` + `manifest.json`。  
Tushare DataJob、AKTools、东财 curl 三条在线拉数链路与 Qlib 重复，且增加 UI/API/测试/文档维护成本。

## 决策

**方案 A（激进）**：删除在线拉数产品路径；数据准备唯一入口为 Qlib 导入（`/data` 页 + API）。

## 范围

- 删除 `data/job/*`、`data/aktools/*`、Tushare fetcher 全包
- 删除 UC1 拉数按钮、DataJob SSE、相关 API
- Agent `ProposeFetchTool` → `ProposeImportQlibTool`（或只读缺口报告）
- 删除/归档东财、Tushare、AKTools 脚本与过期文档
- 更新 `openspec/specs/crquant.md` 数据章节

## 非范围

- 不改选股/回测读 CSV 契约（`DataCatalog` / `CsvBarStore`）
- 不删 `qlib/*`、`DataDashboard`、`/data` 页
- 本期不实现 Tushare PE/PB 因子（另开 change）

## 风险

- watchlist 中有 qlib_bin 未收录的代码 → 导入失败需在 UI 明确提示
- 无网络时无法「现场拉数」→ 接受；依赖本地 qlib_bin 更新
