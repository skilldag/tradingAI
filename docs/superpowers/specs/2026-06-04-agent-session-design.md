# Agent Session 多轮对话

**目标**：替换 `/api/agent/chat` 单轮实现，接入 `cragent/session`；对话 + 工坊 Tab 共用 session；支持历史回放、新对话、合并历史 session。

**依赖**：[2026-06-06-quant-shell-agent-design.md](./2026-06-06-quant-shell-agent-design.md)、[2026-06-04-strategy-workshop-design.md](./2026-06-04-strategy-workshop-design.md)

**OpenSpec**：`openspec/changes/feat-agent-session/`

---

## 决策

| 维度 | 选择 |
|------|------|
| Session 边界 | 对话 + 工坊共用一条 active session |
| 持久化 | 磁盘；`make restart` 后保留 |
| 存储 | `~/.squant/memory.json`（`SQUANT_SESSION_DIR` 可覆盖；旧 `CR_AGENT_SESSION_DIR` 仍有效） |
| UI | 服务端回放 +「新对话」+ 历史多选合并 |
| 集成 | 库集成（非 servermod HTTP） |
| 合并语义 | 只合并各 session 的 summary/label 进 active.summary；不复制 turns |

---

## 架构

```text
Dock（chat / workshop 共用 chatLog）
  GET  /api/agent/session
  POST /api/agent/session/new
  POST /api/agent/session/merge
  POST /api/agent/chat  → runTurn + appendTurns + compaction

LocalUiServer
  AgentSessionHolder.sessionStore  (singleton)
  QuantShellAgent(root, store)
```

`SessionCompactionRunner` 从 `cragent/servermod` 迁至 `cragent/session`，避免 crquant 依赖 Pekko。

---

## SessionStore 扩展

| 方法 | 行为 |
|------|------|
| `listSessions()` | 按 `updatedAt` 降序；id / label / summaryPreview / updatedAt / active |
| `startNewSession()` | 等同 `clearActive()`；返回新 id |
| `mergeSessionsIntoActive(ids)` | 跳过 active、去重；各源 summary（空则 label）写入 active.summary 的 `### Merged from [...]` 块 |

---

## API

**GET `/api/agent/session`**

```json
{
  "sessionId": "s_...",
  "turns": [{ "role": "user|assistant", "content": "..." }],
  "sessions": [{ "id", "label", "summaryPreview", "updatedAt", "active" }]
}
```

UI 回放仅展示 `user` / `assistant`；tool 消息可不返回或省略 content。

**POST `/api/agent/session/new`** → `{ "sessionId" }`

**POST `/api/agent/session/merge`** — `{ "sourceSessionIds": ["s_..."] }` → `{ "ok", "sessionId", "mergedCount" }`

**POST `/api/agent/chat`** — `{ "message" }` → `{ "reply", "pending", "sessionId" }`（向后兼容）

---

## UI（Dock）

- 展开 Dock：`GET /api/agent/session` 渲染线程
- `sendChat`：本地 append user → POST → append assistant
- 「新对话」：`POST session/new`，清空 chatLog
- 「历史」面板：sessions 列表 + checkbox +「合并到当前」
- Plan Tab 仍走 `/api/plan`，不进 chat turns

---

## 构建

```scala
// build.mill crquant
def moduleDeps = Seq(cragentCore, cragentSession, cragentGraph, cragentRunsvc)
```

---

## 测试

| 文件 | 内容 |
|------|------|
| `cragent/session/.../SessionStoreMergeIntegration.scala` | 两 session 写 summary → merge → active 含两段 |
| `crquant/test/.../AgentSessionApiIntegration.scala` | 临时 session dir → GET / new / merge |

单文件单 `@munit.Test`；不依赖 OpenAI。

---

## 易错点

| 点 | 说明 |
|----|------|
| CLI/UI 共用 memory | CLI `clear` 与 UI「新对话」互相可见 |
| SessionStore 非线程安全 | 单 JVM HttpServer 串行可接受；必要时 synchronized |
| 每请求 new QuantShellAgent | 改为 singleton store + 复用 agent 实例 |
| compaction | 默认 12 轮；merge 不复制 turns |
| `.gitignore` | `~/.squant` 不在 repo，无需改 ignore |

---

## 非目标

- SSE 流式 chat → 见 [2026-06-04-agent-chat-stream-design.md](./2026-06-04-agent-chat-stream-design.md)
- 单条 message cherry-pick
- Agent 回复自动更新 StrategySpec
- 多 active session 并行
