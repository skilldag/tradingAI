# Proposal: Agent Session 多轮

## 为什么

当前 `/api/agent/chat` 每次 `agent.run()` 无 history，Dock 只显示最后一条回复。策略工坊 P3 要求「三条 chip → 同一多轮对话」；建池与工坊探讨也应共享上下文。`cragent/session` 已在 CLI/HTTP 实现，crquant 应库集成而非重写。

## 做什么

- `crquant` 依赖 `cragentSession`；`QuantShellAgent` 改用 `runTurn` + `WorkingContext` + `appendTurns`
- 扩展 `SessionStore`：list / new / merge；迁移 `SessionCompactionRunner` 到 session 模块
- API：`GET/POST /api/agent/session*`；chat 返回 `sessionId`
- Dock UI：多轮线程、新对话、历史合并面板

## 不做什么

- SSE 流式
- Agent 自动更新 StrategySpec
- 单条 message 级 cherry-pick
