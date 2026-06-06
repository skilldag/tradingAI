# Design: feat-agent-panel-scope

详见 [docs/superpowers/specs/2026-06-06-agent-panel-scope-design.md](../../../docs/superpowers/specs/2026-06-06-agent-panel-scope-design.md)。

## 要点

- Scope：`strategy:{id}` 一策略一会话；`global` 用于控制台/数据/无策略 Run
- UI：共享 `agent-panel.js` 右侧抽屉；工坊/Plan 留控制台 Dock
- 上下文：`window.CrqAgentContext` + pathname 规则 `resolveScope()`
