# Tasks: feat-agent-panel-scope

## T1: Session scope 后端
- [x] `Models.scala` — `ChatSessionNode.scopeKey`；`SessionListEntry.scopeKey`
- [x] `SessionStore` — `sessionForScope` / `activateScope` / `resetScopeTurns`；global 迁移
- [x] `SessionStoreScopeIntegration.scala`（单测函数）
- [x] `AgentSessionJson.scopeJson`；GET session 输出 scopeKey
- [x] `AgentSessionHandler` — POST `/scope`、POST `/reset`
- [x] `AgentChatHandler` — 解析可选 `scopeKey`
- [x] `LocalUiServer` 注册新路由
- [x] `AgentScopeSessionIntegration.scala`（crquant 单集成测）

## T2: agent-panel 前端组件
- [x] 新建 `assets/agent-panel.css` — 抽屉浮层样式
- [x] 新建 `assets/agent-panel.js` — resolveScope、open/close、scope 切换、stream chat、pending
- [x] `nav.js` — AI 按钮、加载 panel、全局快捷键
- [x] `index.html` — Dock 对话委托 CrqAgentPanel；兼容旧 query 开浮层
- [x] `strategy.html` — CrqAgentContext、btnAiEdit → openAgentPanel、strategy-updated 监听
- [x] `research.html` — CrqAgentContext on selectRun、btnAgent → openAgentPanel

## T3: 验证
- [x] `mill cragentSession.test` + `mill crquant.test` 通过
- [ ] 手动：策略页改稿不跳转；换策略会话隔离；研究页同 strategyId 同会话
