# Proposal: 全站 Agent 浮层与 Scope 会话

## 为什么

「与 AI 对话改稿」当前跳转 `/?strategyId=&dock=chat`，离开策略编辑页，打断改稿流程。用户需要在任意页面呼出对话、自动识别上下文，且一策略一会话（策略页与研究页共用）。

## 做什么

- `ChatSessionNode` 增加 `scopeKey`；`SessionStore.sessionForScope` / `activateScope`
- API：`POST /api/agent/session/scope`；`POST /api/agent/chat` 可选 `scopeKey`
- 新建 `agent-panel.js` + `agent-panel.css`；`nav.js` 全站注入 AI 按钮与浮层
- `strategy.html` / `research.html` 注册 `CrqAgentContext`；改稿按钮不再跳转
- `index.html` Dock 对话复用 panel 模块
- 集成测 `AgentScopeSessionIntegration`

## 不做什么

- 一策略多会话 UI
- 浮层内工坊 / Plan
- 按 runId 单独 scope
- SSE 协议变更

## 设计文档

`docs/superpowers/specs/2026-06-06-agent-panel-scope-design.md`
