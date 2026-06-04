# Tasks: feat-agent-session

## T1: cragent session 模块
- [x] `SessionStore` 增加 `listSessions` / `startNewSession` / `mergeSessionsIntoActive`
- [x] `SessionListEntry`（或等价）放 `Models.scala`
- [x] `SessionCompactionRunner` 迁至 `cragent/session`；`servermod` 改 import
- [x] `SessionStoreMergeIntegration.scala`（单测函数）

## T2: crquant 依赖与 Agent
- [x] `build.mill`：`crquant.moduleDeps` 加 `cragentSession`
- [x] `AgentSessionHolder`：单例 `SessionStore()`
- [x] `QuantShellAgent`：`runTurn` + `WorkingContext` + `appendTurns` + compaction
- [x] `AgentChatHandler`：复用 holder；响应含 `sessionId`

## T3: Session HTTP API
- [x] `AgentSessionHandler`：GET session / POST new / POST merge
- [x] `LocalUiServer` 注册 `/api/agent/session`、`/api/agent/session/new`、`/api/agent/session/merge`
- [x] `AgentSessionApiIntegration.scala`（单测函数，临时 session dir）

## T4: Dock UI
- [x] `chatLog` 多轮渲染（user/assistant）；展开 Dock 时 GET session
- [x] 「新对话」「历史」面板 + 合并按钮
- [x] 工坊 Tab 共用同一 session（不改 sendChat 分支）

## T5: 文档
- [x] `todo.md`：Session 多轮标 done
- [x] `docs/CR-AGENT-INTEGRATION-zh.md`：补充 session API 一句
