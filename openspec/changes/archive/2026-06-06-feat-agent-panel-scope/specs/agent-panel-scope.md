# Spec Delta: Agent Panel Scope

## Session

- `ChatSessionNode` MUST 支持可选 `scopeKey: Option[String]`
- 同一 `scopeKey` MUST 映射到唯一 session（get-or-create）
- `strategy:{id}` 与 `global` 为合法 scope

## API

- `POST /api/agent/session/scope` — body `{ scopeKey }` → `{ ok, sessionId, scopeKey, label, turns }`
- `POST /api/agent/chat` — 可选 `scopeKey`；提供时先 activate 再 runTurn
- `GET /api/agent/session` — sessions 列表含 `scopeKey`
- `POST /api/agent/session/reset` — body `{ scopeKey }` 清空该 scope session 的 turns（「新对话」）

## UI

- 全站顶栏 AI 按钮；快捷键 `/`、`⌘K`
- 浮层打开不导航；标题显示 scope（策略名或「通用」）
- 策略页「与 AI 对话改稿」→ `openAgentPanel()`
- 研究页选中 Run → scope 来自 `run.strategyId`，无则 `global`
- pending 确认后 dispatch `crquant:strategy-updated`

## 非目标

- 浮层工坊/Plan
- runId scope
- 多 session per strategy
