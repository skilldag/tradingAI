# 后台 qfq 数据下载服务

**决策**（brainstorm 2026-06-04）

| 维度 | 选择 |
|------|------|
| 分阶段 | D：`A 可靠性 → B SSE → C 持久化` |
| 架构 | 方案 2：独立 `crquant.data.job` 模块，UI 只调 API / 订阅事件 |
| 数据源 | **仅 Tushare** `pro_bar` qfq；**删除东财**路径与降级 |
| v0 | `DataDownloadService` 迁移/替换为 `DataJobService` |

**依赖**：`TushareProBarFetcher`、`TushareConfig`（`TU_TOKEN` / `TUSHARE_TOKEN` + `.env`）、`DataCatalog` / `manifest.json`

---

## 1. 目标与非目标

**目标**

- Web / Agent 触发 watchlist（或指定列表）**后台**拉 qfq，HTTP 立即返回 `taskId`
- 单票失败不中断整批；可取消；可重试（网络类）
- 进度与结果：**通知列表** + Phase B **SSE**；Phase C **重启可查看历史任务**

**非目标**

- 东财 `fetch-daily-curl`、shell 脚本作为产品路径（脚本可保留仓库作手工调试，UI/服务不调用）
- 运行时选股/回测直连 Tushare
- 分布式队列、Redis、多进程 worker
- Plan Tab SSE（仍 2s 轮询）

---

## 2. 架构

```text
UI / Agent Tools
  → POST /api/data/download | /api/run fetch_all_qfq | confirm pending FetchQfq
  → DataJobService.start(...)
       → JobStore（内存；Phase C → data/jobs/{id}.json）
       → JobRunner（单 worker 串行）
            → TushareQfqFetcher（唯一实现）
       → NotificationHub
  ← GET /api/state（downloadJob + notifications）
  ← GET /api/data/job/stream（Phase B，SSE）
```

**进程**：与 `LocalUiServer` 同 JVM；`HttpServer` 使用线程池（已具备），长活任务在 `JobRunner` 专用线程。

---

## 3. 模块与文件（Phase A 落地）

| 文件 | 职责 |
|------|------|
| `data/job/DataJob.scala` | 任务 + 单票状态 + `JobStatus` enum |
| `data/job/JobErrorKind.scala` | `NO_TOKEN` `TUSHARE_POINTS` `NETWORK` `EMPTY_DATA` `CANCELLED` |
| `data/job/QfqFetcher.scala` | port：`fetch(symbol, start, end, dataRoot)` |
| `data/job/TushareQfqFetcher.scala` | 包装 `TushareProBarFetcher` |
| `data/job/JobStore.scala` | 当前 job + 历史（Phase C 写盘） |
| `data/job/NotificationHub.scala` | 环形通知 + SSE 订阅列表（Phase B） |
| `data/job/DataJobService.scala` | `start` / `cancel` / `activeJob` / JSON 序列化 |
| `data/job/JobRunner.scala` | 执行循环、重试、取消检查 |
| `ui/DataJobApi.scala` | `UiBackend` 委托：startDownload、state 片段 |
| `ui/DataJobStreamHandler.scala` | Phase B：SSE |

**废弃/迁移**：`ui/DataDownloadService` → 薄适配层调用 `DataJobService` 或删除。

---

## 4. 任务模型

```scala
enum JobStatus: Running, Done, Failed, Cancelled

final case class SymbolTask(symbol: String, status: String, error: Option[String], source: String = "tushare")
final case class DataJob(
  id: String,
  kind: String,           // "qfq_batch"
  status: JobStatus,
  symbols: Seq[String],
  symbolTasks: Seq[SymbolTask],
  ok: Int,
  failed: Int,
  startedAt: Long,
  finishedAt: Option[Long],
)
```

- `progress`：`completed = symbolTasks.count(终态)` / `total = symbols.size`
- 终态 job：`failed > 0 && ok > 0` → `Done`（部分成功）；`ok == 0` → `Failed`

---

## 5. 执行策略（Phase A）

| 规则 | 说明 |
|------|------|
| 并发 | 全局 **单 worker**；新 `start` 时若已有 `Running` → 拒绝 |
| 串行拉票 | 尊重 `RateLimiter`（约 50 次/分） |
| 单票失败 | 记录 `SymbolTask` 错误，**继续下一只** |
| 重试 | 每票最多 **2 次**；仅 `NETWORK` / HTTP 超时重试；退避 2s、4s |
| 取消 | `cancel(jobId)` 设 flag；**票与票之间**检查，不杀进行中 HTTP |
| 日期 | 默认 `20200101` .. 今日 `yyyyMMdd`（与现脚本一致） |
| 输出 | `data/daily/qfq/{symbol}.csv` + `manifest.json` upsert（沿用 `TushareProBarFetcher`） |

**启动前校验**：`TushareConfig()` 可读 token；`symbols` 非空。

---

## 6. API

### Phase A

| 方法 | 路径 | body | 响应 |
|------|------|------|------|
| POST | `/api/data/download` | `{ "symbols": "000001,600519" }` 或空 → watchlist | `{ ok, taskId?, error? }` |
| POST | `/api/run` | `action=fetch_all_qfq` | 同上 |
| POST | `/api/data/job/{id}/cancel` | — | `{ ok }` |
| POST | `/api/confirm` | pending `FetchQfq` | 创建 **单票** job，立即返回；pending 移除 |
| GET | `/api/state` | — | 含 `downloadJob`, `notifications` |

`downloadJob` JSON 与现 v0 字段兼容并扩展 `symbolTasks`。

### Phase B

`GET /api/data/job/stream?taskId=` → `text/event-stream`

| event | data | UI |
|-------|------|-----|
| `job_started` | `taskId`, `total` | 进度 0/N |
| `symbol_started` | `symbol`, `index` | 当前票 |
| `symbol_done` | `symbol`, `ok`, `failed` | 勾/叉 |
| `symbol_failed` | `symbol`, `message`, `kind` | 黄字 |
| `job_done` | `ok`, `failed`, `status` | 刷新 pool；停 SSE |
| `error` | `message` | 红字 |

SSE 断开时 fallback：`/api/state` 每 30s 轮询（非 2s）。

### Phase C

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/data/jobs` | 最近 5 条任务摘要 |
| 磁盘 | `data/jobs/{id}.json` | 任务快照 |
| 磁盘 | `data/jobs/{id}.log` | 可选：Tushare 错误摘要 |

启动 UI：`Running` → 标 `interrupted`（不自动 resume，避免重复扣积分）。

---

## 7. UI（UC1）

- **③ 后台拉全部 qfq**：`fetch_all_qfq` → 立即提示 `taskId`
- **② 拉单票**：pending 或直接 job；不阻塞按钮（`busy` 仅用于同步 mill 类操作）
- **通知条** `#notifyBar`：`info` / `warn`
- **进度** `#downloadStatus` + Phase B 进度条
- 文案：仅 Tushare；积分不足时显示 `TUSHARE_POINTS` 说明

**删除/隐藏**：东财相关按钮文案、`fetch-daily-curl.sh` 引导。

---

## 8. Agent

- `CrquantTools` 拉 qfq：继续 `propose` pending；确认后走 **同一** `DataJobService`
- 可选后续：`crquant_start_qfq_download` tool 直接 `start`（不经 pending）

---

## 9. 错误与易错点

| 现象 | 原因 | 处理 |
|------|------|------|
| 启动即失败 | 无 `TU_TOKEN`/`TUSHARE_TOKEN` | `NO_TOKEN`，提示写 `.env` |
| `pro_bar` 权限错误 | 积分 &lt; 2000 | `TUSHARE_POINTS`，提示升级或手工 CSV |
| 单票 empty | 停牌/代码错 | `EMPTY_DATA`，记入 failed，继续 |
| 整批很慢 | 50 次/分 + 6 年日线 | 预期；SSE 缓解焦虑 |
| token 进 git | 误提交 `.env` | `.gitignore` 已有 `data/`；禁止日志打印 token |

**安全**：token 仅环境变量 / `.env`；聊天泄露须轮换。

---

## 10. 测试

| 文件 | 内容 |
|------|------|
| `DataJobServiceIntegration.scala` | 注入 mock `QfqFetcher`；2 票全成功 → `Done` |
| 同上 | 1 成功 1 失败 → `Done`，`failed=1` |
| 同上 | `cancel` 后 status `Cancelled` |

禁止集成测默认打真实 Tushare。

---

## 11. 分阶段交付清单

### Phase A（先做）

- [ ] `data/job/*` 核心 + 迁移 `DataDownloadService`
- [ ] 取消、重试、单票继续
- [ ] `QuantActions.fetchQfq` / pending confirm 走 `DataJobService`
- [ ] 移除服务层东财调用；UI 文案 Tushare-only
- [ ] 集成测 1 文件 1 函数以上

### Phase B

- [ ] `DataJobStreamHandler` + UI SSE 客户端
- [ ] 轮询降为 fallback

### Phase C

- [ ] `data/jobs/*.json` 持久化 + `/api/data/jobs`
- [ ] 启动恢复展示 `interrupted`

---

## 12. 与脚本关系

`scripts/fetch-watchlist-qfq.sh`、`fetch-daily-curl.sh`：**不删除文件**，产品路径不再引用；README 标注「调试/legacy，UI 用后台任务」。
