# Agent Session 多轮 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or executing-plans. Steps use `- [ ]` for tracking.

**Goal:** 将 crquant Agent chat 从单轮改为 cragent Session 多轮，含历史回放、新对话、合并历史 session。

**Architecture:** 进程单例 `SessionStore`（`~/.squant`）；`QuantShellAgent.runTurn` + compaction；JDK HttpServer 新增 session 路由；Dock UI 线程化。

**Tech Stack:** Scala 3.8.3, Mill, cragentCore + cragentSession, munit 集成测

**Spec:** [2026-06-04-agent-session-design.md](../specs/2026-06-04-agent-session-design.md) · OpenSpec `feat-agent-session`

---

## 文件清单

| 操作 | 路径 |
|------|------|
| 修改 | `cragent/session/src/cragent/session/SessionStore.scala` |
| 修改 | `cragent/session/src/cragent/session/Models.scala` |
| 创建 | `cragent/session/src/cragent/session/SessionCompactionRunner.scala` |
| 删除/改 | `cragent/servermod/src/cragent/server/SessionCompactionRunner.scala` → 委托 session |
| 修改 | `cragent/servermod/.../ChatStreamRoutes.scala`, `Main.scala` import |
| 创建 | `cragent/session/test/.../SessionStoreMergeIntegration.scala` |
| 修改 | `build.mill` |
| 创建 | `crquant/src/crquant/ui/AgentSessionHolder.scala` |
| 修改 | `crquant/src/crquant/agent/QuantShellAgent.scala` |
| 修改 | `crquant/src/crquant/ui/AgentChatHandler.scala` |
| 创建 | `crquant/src/crquant/ui/AgentSessionHandler.scala` |
| 修改 | `crquant/src/crquant/ui/LocalUiServer.scala` |
| 修改 | `crquant/resources/ui/index.html` |
| 创建 | `crquant/test/src/crquant/ui/AgentSessionApiIntegration.scala` |

---

### Task 1: SessionStore 扩展 + 合并测

**Files:** `Models.scala`, `SessionStore.scala`, `SessionStoreMergeIntegration.scala`

- [ ] 在 `Models.scala` 增加 `SessionListEntry(id, label, summaryPreview, updatedAt, active)`
- [ ] 实现 `listSessions()`：降序 `updatedAt`；`summaryPreview` 截断 120 字
- [ ] `startNewSession()` 公开包装 `clearActive()`，返回 id
- [ ] `mergeSessionsIntoActive(sourceIds)`：过滤 active/未知 id；写 `### Merged from [id · label]` 块
- [ ] 集成测：temp dir → 两 session（手动改 tree 或两次 clear + appendTurns + updateSummary）→ merge → assert active.summary 含两段

```bash
make stop && mill cragentSession.test
```

---

### Task 2: 迁移 SessionCompactionRunner

**Files:** session 新文件；servermod 删或薄包装

- [ ] 复制 `SessionCompactionRunner` 到 `cragent/session`，包名 `cragent.session`
- [ ] `servermod` 原 object 改为 `type SessionCompactionRunner = cragent.session.SessionCompactionRunner` 或删并改 import
- [ ] `mill cragentServermod.test cragentCli.run --help`（或 `cragentSession.test`）确认编译

---

### Task 3: crquant Agent 多轮

**Files:** `build.mill`, `AgentSessionHolder.scala`, `QuantShellAgent.scala`, `AgentChatHandler.scala`

- [ ] `crquant.moduleDeps` 加 `cragentSession`
- [ ] `AgentSessionHolder`：`lazy val store = new SessionStore()`
- [ ] `QuantShellAgent(qa, store)`：
  - `WorkingContext.build(store.activeSession, store.currentTree)`
  - `systemPrompt = QuantShellAgent.SystemPrompt + "\n\n" + working.contextBlock`
  - `agent.runTurn(..., working.recentMessages, None)`
  - `store.appendTurns(turnMessages)`；`SessionCompactionRunner.maybeSchedule(store, client, config)`
- [ ] `AgentChatHandler` 用 holder；JSON 加 `"sessionId":"..."`

---

### Task 4: Session HTTP + 集成测

**Files:** `AgentSessionHandler.scala`, `LocalUiServer.scala`, `AgentSessionApiIntegration.scala`

- [ ] `GET /api/agent/session`：turns 仅 user/assistant；sessions 列表
- [ ] `POST /api/agent/session/new`
- [ ] `POST /api/agent/session/merge`：解析 `sourceSessionIds` JSON 数组
- [ ] 集成测：设 `SQUANT_SESSION_DIR` 为 temp；HttpServer 或直调 handler；GET → new → merge 断言 JSON

```bash
make stop && mill crquant.test
```

---

### Task 5: Dock UI

**Files:** `index.html`

- [ ] `#chatLog` 改为 div 容器；`renderTurns(turns)` 追加 bubble
- [ ] `loadAgentSession()`：Dock 展开 / 页面 load 时调用
- [ ] Dock 头按钮：「新对话」「历史」toggle 面板
- [ ] 历史列表 checkbox + `mergeSessions(ids)` → POST merge → reload
- [ ] `sendChat`：optimistic user bubble；成功后 append assistant

手动：`make run` → 发两轮 → refresh → 历史仍在 → 新对话 → 选旧 session 合并

---

### Task 6: 文档

- [ ] `todo.md` P3 Session 勾选
- [ ] `CR-AGENT-INTEGRATION-zh.md` 加 session API 表
