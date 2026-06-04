# crquant 进度追踪（新 session 用）

> 最后更新：2026-06-04 · 仓库：`/Users/meetai/source/quant/crquant` · git 初始提交 `567fbd9`

## 产品方向（已定）

- **唯一入口**：`make run` → http://127.0.0.1:8765/（Scala UI）
- **界面**：UC0 建池 → **UC1.5 策略工坊** → UC1 数据 → UC2–UC4；底部 Agent Dock（对话 / 工坊 / Plan）
- **写盘**：凡改 `data/**` 必须 pending + UI 黄条「确认 / 拒绝」
- **策略工坊**：对话收敛假设 → `StrategySpec` → 编译进 UC2/UC3；能力以 `EngineRegistry` 为准
- **Agent 对话**：对话 + 工坊 **共用** 一条 session；持久化 `~/.squant/memory.json`

## 快速命令

```bash
cd /Users/meetai/source/quant/crquant
make run              # UI（默认 8765）
make stop             # 停 UI（释放端口 + Mill 锁）
make restart          # stop + run
PORT=8766 make run    # 换端口
make test             # mill crquant.test（需先 make stop，Mill 单进程锁）

export CR_AGENT_API_KEY=...   # 或 repo 根 .env
# 可选：export SQUANT_SESSION_DIR=...  （默认 ~/.squant；旧 CR_AGENT_SESSION_DIR 仍有效）
```

**易错**：`make run` 运行时 `make test` 会阻塞等待 Mill 锁 → 先 `make stop`。

## 架构（当前）

```text
LocalUiServer (8765)
  ├─ /api/state, /api/run, /api/pending, /api/confirm, /api/reject
  ├─ /api/agent/chat/stream       → QuantShellAgent.chatStream (SSE)
  ├─ /api/agent/chat              → JSON 一次性（集成测）
  ├─ GET  /api/agent/session      → 回放 turns + 历史 session 列表
  ├─ POST /api/agent/session/new  → 新对话
  ├─ POST /api/agent/session/merge → 合并历史 session summary
  ├─ /api/plan                    → QuantPlanRuntime
  └─ /api/workshop/capabilities, /api/workshop/validate

SessionStore (~/.squant/memory.json) ← AgentSessionHolder 进程单例
QuantActions ← UI + Agent；PendingStore 内存

crquant.workshop/  EngineRegistry, StrategyCompiler, StrategyTemplates
crquant.agent/     CrquantTools + WorkshopTools, QuantShellAgent
cragent/           core | session | graph | runsvc | servermod | cli
```

## 关键文档

| 文件 | 内容 |
|------|------|
| [docs/superpowers/specs/2026-06-04-agent-session-design.md](docs/superpowers/specs/2026-06-04-agent-session-design.md) | Session 多轮设计 |
| [docs/superpowers/specs/2026-06-04-agent-chat-stream-design.md](docs/superpowers/specs/2026-06-04-agent-chat-stream-design.md) | 对话 SSE 流式 |
| [docs/superpowers/specs/2026-06-04-strategy-workshop-design.md](docs/superpowers/specs/2026-06-04-strategy-workshop-design.md) | 策略工坊设计 |
| [docs/superpowers/specs/2026-06-06-quant-shell-agent-design.md](docs/superpowers/specs/2026-06-06-quant-shell-agent-design.md) | Shell+Agent |
| [docs/UI-USE-CASES-zh.md](docs/UI-USE-CASES-zh.md) | UC0–UC4（**待补 UC1.5 文案**） |
| [docs/CR-AGENT-INTEGRATION-zh.md](docs/CR-AGENT-INTEGRATION-zh.md) | Agent/Tool/Plan/Session |

OpenSpec（done，待 archive）：`feat-strategy-workshop-*` · `feat-agent-session` · `feat-agent-chat-stream`

## 已完成

- [x] `QuantActions` + `PendingStore`；黄条确认 + **拒绝**
- [x] UC0–UC4 按钮；Agent Dock（对话 / 工坊 / Plan）
- [x] **UC1.5 策略工坊 UI**：流程条、模板、三块状态、锁定预填 UC2、Dock「工坊」Tab
- [x] **策略工坊后台**：`EngineRegistry`（momentum + sma_cross）、validate API、WorkshopTools
- [x] **Agent Session 多轮**：`cragent/session` · Dock 线程回放 · 新对话 · 历史合并 · `~/.squant`
- [x] UC 卡片 **折叠/展开**（localStorage 记忆）
- [x] `make stop` / `make restart`
- [x] 集成测：`WorkshopEngineIntegration`、`AgentSessionApiIntegration`、`SessionStoreMergeIntegration` 等

## 未完成 — 策略工坊（P3 余下）

- [ ] Agent 回复 → **自动更新** StrategySpec（现需手点模板）
- [ ] URL / 研报解析 tool
- [ ] 扩展 `EngineRegistry`：低波、RSI、PE 等（需先实现 `Factor`）
- [ ] UC2 scan **按 Spec 的 factor/topK 执行**（现 SelectionRunner 仍硬编码动量）

## 未完成 — Quant Shell（体验）

- [x] 聊天 SSE 流式
- [ ] Plan SSE / 事件流（现 2s 轮询）
- [ ] Plan 步骤在线编辑
- [ ] 长任务 taskId + 异步 poll
- [ ] Plan API 无 OpenAI 集成测

## 未完成 — 用例 UC

- [ ] **UC1** 批量拉 watchlist qfq + 进度条 + 失败重试
- [ ] **UC1** watchlist 在线编辑
- [ ] **UC2** 因子下拉；asOf 说明
- [ ] **UC3** 回测结构化 + 净值图；样本外区间
- [ ] **UC4** 只在 TopK 内 `SmaCross`
- [ ] **全局** 任务队列 / busy

## 未完成 — 数据 / 引擎

- [ ] 涨跌停 / 停牌
- [ ] 增量拉数 / manifest 自动化
- [ ] `UniverseAdvisor` 规则建池
- [ ] Tushare PE 等因子（2000+ 积分）

## 关键源码路径

| 路径 | 职责 |
|------|------|
| `cragent/session/` | SessionStore, WorkingContext, compaction |
| `crquant/src/crquant/ui/AgentSession*.scala` | session API + JSON + 单例 |
| `crquant/src/crquant/agent/QuantShellAgent.scala` | runTurn 多轮 Agent |
| `crquant/src/crquant/workshop/` | EngineRegistry, StrategyCompiler, Templates |
| `crquant/resources/ui/index.html` | 控制台 + Dock 多轮 + 工坊 |
| `crquant/src/crquant/actions/` | QuantActions, PendingStore |

## 决策记录

| 问题 | 结论 |
|------|------|
| 策略表达 | Spec → 已有 UC 步骤；不够就 **改代码扩 Registry**，非万能配置 |
| 工坊 vs 聚宽 | 工坊 = 收敛假设；代码 IDE 是三期/out-of-band |
| Agent 能力 | 必须先 `crquant_engine_capabilities`；不支持则诚实标黄 |
| Session 边界 | 对话 Tab + 工坊 Tab **共用** active session |
| Session 存储 | 默认 `~/.squant`；`SQUANT_SESSION_DIR` 可覆盖 |
| Session 合并 | 只合并历史 session 的 summary，不复制 turns |
| Mill 锁 | run 与 test 不能并行；用 `make stop` |

## 建议下一项

1. **UC1 批量拉数 + 进度**（当前阻塞：池子全缺 qfq）
2. **UC2 与 StrategySpec 打通**（锁定后 scan 用 Spec 参数）
3. **工坊 P3：Agent 回复自动更新 StrategySpec**
4. **UC3 回测结果进 UI**

---

*新 session：先读本文 + [agent-session-design](docs/superpowers/specs/2026-06-04-agent-session-design.md) 或 [strategy-workshop-design](docs/superpowers/specs/2026-06-04-strategy-workshop-design.md)。*
