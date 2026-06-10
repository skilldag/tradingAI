# Spec Delta: Agent Chat UI

## 共享模块

- MUST 提供 `window.CrqChatUi`，含 `ensureShell`、`render`、`renderLive`、`scrollToBottom`
- MUST 由 `nav.js` 全站注入 `agent-chat-ui.css` 与 `agent-chat-ui.js`（先于 `agent-panel.js`）

## 布局

- user turn MUST 右对齐气泡，assistant MUST 左对齐
- MUST 去掉 `你:` / `Agent:` 文本前缀
- 新消息发送后 MUST auto-scroll 到底（与现行为一致）

## 问题导航轨

- MUST 仅为 user 消息建立锚点 `crq-turn-{i}`
- 0 条 user 消息时 MUST 隐藏 rail
- 桌面（>640px）hover 圆点 MUST 显示 ±2 条 user 问题摘要 preview（不含 assistant）
- 点击圆点或 preview 项 MUST smooth scroll 到对应问题
- 点击后圆点 MUST 高亮 2s；MUST NOT 实现 scroll spy
- 窄屏（≤640px）MUST 保留细圆点点击跳转，MUST NOT 显示 hover preview

## 推理展示

- 历史 assistant 含 `reasoningContent` 时 MUST 使用 `<details>` 默认 closed
- SSE 流式 thinking MUST 在 live 块内展开；结束后 MUST 折叠进 details

## 覆盖范围

- `#crq-agent-panel` 浮层 chat 区 MUST 使用 `CrqChatUi`
- 控制台 Dock 对话 Tab `#chatLog` MUST 使用同一模块
- 未来策略页嵌入对话 MUST 可复用 `ensureShell` + `render`

## 非目标

- 修改 `/api/agent/chat/stream` 或 session 存储格式
- Plan Tab 气泡化
- 导航 preview 展示 assistant 内容
