# Tasks: feat-agent-chat-ui

## T1: agent-chat-ui 模块
- [x] 新增 `agent-chat-ui.css`：shell、气泡、nav rail、preview、窄屏 media query
- [x] 新增 `agent-chat-ui.js`：`ensureShell`、`render`、`renderLive`、`syncNavRail`、`jumpToTurn`
- [x] `nav.js` 注入 chat-ui 资源（在 panel 之前）

## T2: 浮层接入
- [x] `agent-panel.js`：`ensurePanelDom` 使用 shell；渲染改调 `CrqChatUi`
- [x] `agent-panel.css`：移除旧 `.crq-agent-turn` 样式；chat 区交给 shell
- [x] `bindDock` 适配 scroll 节点

## T3: Dock 接入
- [x] `index.html`：移除 `.chat-turn` 样式与重复 render 函数
- [x] `index.html`：`#chatLog` 外包 shell；SSE/live 改调 `CrqChatUi`
- [x] 确认 Plan Tab 占位逻辑不受影响

## T4: 手动验证
- [ ] 浮层：3 问气泡 + 导航 preview + 跳转
- [ ] 流式 thinking 展开/折叠
- [ ] Dock 与浮层一致
- [ ] 640px 细点无 preview
