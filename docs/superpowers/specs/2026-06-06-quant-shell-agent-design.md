# Quant Shell：Agent + UI 统一入口

**目标**：`mill runMain examples.CrquantUi` 为量化系统唯一产品入口；用例轨（UC0–UC4）为主，底部聊天为辅；Agent 可触发全流程，**所有写盘经 UI 确认**。

**依赖**：[2026-06-05-stock-selection-design.md](./2026-06-05-stock-selection-design.md)、[CR-AGENT-INTEGRATION-zh.md](../../CR-AGENT-INTEGRATION-zh.md)

**决策记录**（brainstorm 2026-06-06）

| 维度 | 选择 |
|------|------|
| 集成 | crquant 宿主 + `cr-agent.core` 库（非双进程 HTTP） |
| 界面 | B 用例优先 + 底部聊天 |
| Agent | C 可触发读/算/跑；写盘走 pending |
| 写盘 | C 凡落 `data/**` 均需确认（含 qfq、watchlist、selection CSV） |

---

## 1. 非目标

- 合并 cr-agent 全仓库（`cli` / `servermod` / `graph`）
- 聊天替代 UC1–UC4 主界面（聊天不抢主轨）
- Agent 无确认直接写 `data/`
- 二期：SSE 流式、批量拉数进度条、净值图（本 spec 不展开）

---

## 2. 架构

```text
用户 → http://127.0.0.1:8765 (LocalUiServer / QuantShell)
         │
         ├─ 主区：UC0–UC4（①数据→②选股→③验证→④择时）
         ├─ 辅区：底部聊天（可收起）
         └─ API
              GET  /api/state
              POST /api/run          ← 已确认或只读/stdout 类
              POST /api/agent/chat
              GET  /api/pending
              POST /api/confirm

crquant.actions.QuantActions     ← 从 UiBackend 抽出
         ↑              ↑
    UI 按钮         crquant.agent.* Tool → cr-agent.core Agent

cragent/ 全模块（core/session/graph/runsvc/servermod/cli，Scala 3.8.3）
```

**原则**

- 按钮与 Agent **同一套** `QuantActions` / pending 规则。
- 无 `OPENAI_API_KEY` 时：用例按钮仍可用，聊天区提示配置。
- `CRQUANT_ROOT` = 进程 `user.dir`（repo 根），与现 UI 一致。

---

## 3. QuantActions 与操作分类

包：`crquant.actions.QuantActions`（`LocalUiServer` 仅 HTTP + 调 Actions）。

| Action | UC | 执行方式 |
|--------|-----|----------|
| `pool_status` | 0/1 | 即时，只读 JSON |
| `init_pool` | 1 | pending → confirm → copy template |
| `save_watchlist` | 0 | pending → confirm → 写 `watchlist.txt` |
| `fetch_qfq` | 1 | pending → confirm → `scripts/fetch-daily-curl.sh` |
| `scan` | 2 | pending → confirm → `StockSelectionScan` |
| `portfolio_backtest` | 3 | 即时（仅 stdout，不改 `data/`） |
| `single_backtest` | 4 | 即时（仅 stdout） |

**PendingAction**（内存，单 JVM）：

- 字段：`id`, `kind`, `summary`, `payload`, `createdAt`
- Tool `propose_*` / UI 危险按钮 → 只 `PendingStore.add`
- `POST /api/confirm { pendingId }` → `QuantActions.executeConfirmed` → 移除 pending
- 过期 30min；队列上限 5；`busy` 时拒绝新执行

---

## 4. Agent Tools（crquant.agent）

注册于 `CrquantToolRegistry`，构造时注入 `Path root`。

| Tool | 行为 |
|------|------|
| `crquant_pool_status` | 调 `pool_status` |
| `crquant_propose_watchlist` | 参数 `lines`/`rationale` → pending |
| `crquant_propose_init_pool` | pending |
| `crquant_propose_fetch` | 参数 `symbol` → pending |
| `crquant_propose_scan` | 参数 `topK`, `asOf?` → pending |
| `crquant_run_portfolio_backtest` | 即时 `portfolio_backtest` |
| `crquant_run_single_backtest` | 即时 `single_backtest` |

**System prompt 硬规则**

1. 改池/拉数/选股前必须先 `crquant_pool_status`。
2. 禁止调用会直接写盘的 execute；只用 `propose_*`。
3. 不得推荐 status 里 `hasQfq=false` 的票作为已可回测标的。

`QuantShellAgent`：封装 `Agent` + `AgentConfig` + `ExecutionContext`（`global` 或固定线程池）。

---

## 5. UI

- **布局**：保持现有 UC1–UC4 + 流程条；新增 **UC0 · 建池（Agent）** 折叠块（链到集成说明）。
- **聊天**：页面底部 ~200px，`POST /api/agent/chat`；回复后若有 `pending` 刷新黄条。
- **Pending 条**：流程条下全局 `[确认] [拒绝]`，与 Agent/按钮共用。
- **按钮**：`init_pool` / `fetch` / `scan` 走 pending（与 Agent 一致）；回测按钮仍即时。
- **门禁**：UC2/UC3 仍要求池内全 qfq（现有逻辑不变）。

---

## 6. 构建与依赖

**cragent/**（已迁入 monorepo，`build.mill` 中 `cragentCore` … `cragentCli`）

- `graph` + `runsvc`：plan → 用户确认 → DAG 执行（勿删）
- `session`：多轮记忆；`servermod`/`cli`：HTTP 与终端入口

**crquant** `build.mill`

- `moduleDeps = Seq(cragentCore)`；量化 Tool 在 `crquant/agent/*`

**易错**

| 点 | 说明 |
|----|------|
| 双写路径 | Tool 与 `UiBackend` 禁止各写一套 shell 命令 |
| selection 也是写 | 用户选 C：scan 必须 pending |
| 子进程 cwd | `runProcess` / `runMill` 必须 `directory(root)` |
| Agent 阻塞 | HTTP 线程上 `Await` 需超时；长任务先返回「已提交 pending」 |
| 无 API Key | `/api/agent/chat` 返回 503 + 文案，不拖垮 `/api/run` |

---

## 7. API 契约（一期）

**GET `/api/state`** — 现有，可增 `pendingCount`。

**POST `/api/run`** — body `{ "action", "topK?", "symbol?", "asOf?" }`；写类 action 改为创建 pending 或要求 body 带 `pendingId`（已确认）。

**POST `/api/agent/chat`** — `{ "message": "..." }` → `{ "reply": "...", "pending": [{ "id", "summary" }] }`

**GET `/api/pending`** — `{ "items": [...] }`

**POST `/api/confirm`** — `{ "pendingId": "..." }` → `{ "ok", "output" }`

**POST `/api/reject`** — `{ "pendingId": "..." }` → 删除 pending

二期：`text/event-stream` 流式，接口可增 `Accept` 协商。

---

## 8. 测试

| 文件 | 测什么 |
|------|--------|
| `QuantActionsPoolStatusIntegration.scala` | 临时目录 + watchlist → status 含 hasQfq |
| `PendingConfirmIntegration.scala` | propose save_watchlist → confirm → 文件内容 |
| `QuantActionsScanPendingIntegration.scala` | scan 未 confirm 无 selection 文件；confirm 后有 |

规则：每文件一个 `@munit.Test` 集成函数；不依赖外网/OpenAI。

---

## 9. 分期

| 期 | 交付 |
|----|------|
| **P0** | `QuantActions` + `PendingStore`；UI 写操作确认；`/api/pending` `/api/confirm` |
| **P1** | cr-agent.core 依赖 + Tools + `/api/agent/chat` + UC0 + 底部聊天 |
| **P2** | SSE、拉数进度、文档 `CR-AGENT-INTEGRATION` 改为库集成主路径 |

---

## 10. 文档同步

- `docs/UI-USE-CASES-zh.md`：UC0 并入壳内；调用改为 QuantActions
- `docs/CR-AGENT-INTEGRATION-zh.md`：主路径改为 core 库 + Tools 列表
- `README.md`：产品入口一句 `scripts/crquant-ui.sh`
