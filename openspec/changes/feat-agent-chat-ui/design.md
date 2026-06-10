# Design: feat-agent-chat-ui

完整设计见 [docs/superpowers/specs/2026-06-06-agent-chat-ui-design.md](../../../docs/superpowers/specs/2026-06-06-agent-chat-ui-design.md)。

## 架构要点

- 新增 `agent-chat-ui.js` / `agent-chat-ui.css`，导出 `window.CrqChatUi`
- `nav.js` 在 `agent-panel.js` 之前注入 chat-ui 资源
- `agent-panel.js` 删除内联 turn 渲染，改调 `CrqChatUi`
- `index.html` Dock 删除重复 `renderChatLog` / live 渲染，改 `bindDock` + `CrqChatUi`

## DOM 壳

`ensureShell(container)` 将裸 `#chatLog` 包成 `.crq-chat-shell`，返回 `{ scrollEl, railEl }`。

## 导航轨算法

render 后遍历 user turns，按 `offsetTop/scrollHeight` 定位圆点；`ResizeObserver` 或 window resize 重算。
