# Spec 增量：数据层

## 数据源（替换旧规范）

**唯一产品路径**：本地 Qlib bin → crquant CSV。

| 步骤 | 行为 |
|------|------|
| 配置 | `QLIB_DATA_ROOT` 默认 `~/Downloads/qlib_bin` |
| 导入 | `QlibImporter.importSymbols` → `data/daily/qfq/{symbol}.csv` + `manifest.json`（`source=qlib_bin`） |
| 读取 | `DataCatalog.resolvePath` / `loadSeries`（不变） |
| UI | `/data` 总览 + UC1「从 Qlib 导入 watchlist」 |

## 移除（不再支持）

- Tushare `DataJob` 批量/单票 qfq 下载
- AKTools `AktoolsFetcher`
- 东财 `fetch-daily-curl`
- API：`/api/data/download`、`/api/data/job/*`
- Pending：`FetchQfq`
- Agent tool：`crquant_propose_fetch`

## 保留 API

| 方法 | 路径 |
|------|------|
| GET | `/api/data/dashboard` |
| POST | `/api/data/import-qlib` |

## 错误处理

- Qlib 根目录不存在：dashboard `qlib.available=false`，导入返回明确错误
- 单票不在 qlib_bin：`import` 的 `failed[]` 含 symbol + reason
- watchlist 有 CSV 缺口：UC1 表格 `qfq=无`，引导用户导入或调整 watchlist
