# Agent 对话 UI（DeepSeek 风格）

**目标**：全站对话面（浮层 Modal、控制台 Dock、未来策略页）共用 DeepSeek 式布局：用户气泡右对齐、助手左对齐；滚动区左侧问题导航轨（悬浮预览问题、点击跳转）。

**依赖**：[2026-06-06-agent-panel-modal-design.md](./2026-06-06-agent-panel-modal-design.md)、[2026-06-04-agent-chat-stream-design.md](./2026-06-04-agent-chat-stream-design.md)

---

## 决策

| 维度 | 选择 |
|------|------|
| 范围 | C：浮层 + Dock + 未来嵌入面，共用 `CrqChatUi` |
| 实现 | 方案 1：新增 `agent-chat-ui.js/css`，`agent-panel.js` 与 `index.html` 复用 |
| 推理 | B：默认 `<details closed>`；流式阶段临时展开 |
| 导航预览 | 仅 user 问题摘要；以圆点为中心 ±2 条 |
| 窄屏 | A：细圆点保留，无 preview，点击跳转 |
| Scroll spy | B：不做；点击跳转时圆点高亮 2s |
| 后端 | 不改 API / session 模型 |

---

## DOM

```text
.crq-chat-shell
├── .crq-chat-nav-rail
│   ├── .crq-nav-dot[data-turn]
│   └── .crq-nav-preview（桌面 hover）
└── .crq-chat-scroll（原 chatLog 滚动容器）
    └── .crq-chat-turn.user | .assistant
```

每条 user turn：`id="crq-turn-{i}"`（i 为 user 序号）。

---

## 气泡

- **user**：`align-self: flex-end`，`max-width: 85%`，蓝色圆角气泡，无 `你:` 前缀
- **assistant**：`align-self: flex-start`，`max-width: 92%`，浅底气泡，无 `Agent:` 前缀
- **scroll 区**：`flex column`，`gap: 0.75rem`；新消息仍 auto-scroll 到底

---

## 导航轨

- 锚点：仅 user 消息；0 条 user → 隐藏 rail
- 圆点位置：`(turnEl.offsetTop / scrollHeight) × railHeight`
- 桌面 hover：preview 显示 ±2 条问题（各 ~48 字），不含回答；preview 项可点击跳转
- 点击：`scrollIntoView({ behavior: 'smooth', block: 'start' })` + `.crq-nav-dot-active` 2s
- 窄屏 `≤640px`：圆点 4–5px，rail ~12px，无 preview

---

## 推理 / 流式

| 阶段 | UI |
|------|-----|
| 历史 | `reasoningContent` → `<details class="crq-reasoning"><summary>思考过程</summary>`，closed |
| 流式 | `.crq-reasoning-live` 展开 + tool 行 + answer body |
| 结束 | thinking 收进 details closed；移除 `.crq-chat-live` |

---

## CrqChatUi API

```javascript
CrqChatUi.ensureShell(containerEl)  // → { scrollEl, railEl }
CrqChatUi.render(scrollEl, turns, opts)
CrqChatUi.renderLive(scrollEl, liveState)
CrqChatUi.scrollToBottom(scrollEl)
```

---

## 改动文件

| 操作 | 路径 |
|------|------|
| 新增 | `crquant/resources/ui/assets/agent-chat-ui.js` |
| 新增 | `crquant/resources/ui/assets/agent-chat-ui.css` |
| 修改 | `crquant/resources/ui/assets/agent-panel.js` |
| 修改 | `crquant/resources/ui/assets/agent-panel.css` |
| 修改 | `crquant/resources/ui/assets/nav.js` |
| 修改 | `crquant/resources/ui/index.html` |

---

## 易错点

- `index.html` 仍有独立 `renderChatLog` — 必须迁到 `CrqChatUi`，否则 Dock/浮层漂移
- `bindDock` 须传 `.crq-chat-scroll`，不是外层 shell
- nav 位置须在 `render` 与 `resize` 后重算；流式 append 时也要 sync
- Plan Tab 误改 `#chatLog` 的 Plan 占位逻辑 — Plan 仍用 hint 文本，不走气泡

---

## 验证（手动）

1. 浮层连发 3 问 → 右/左气泡 + 3 导航点
2. hover 圆点 → 仅问题 preview；点击 scroll + 高亮
3. 流式 thinking 展开 → 结束后折叠
4. Dock 对话 Tab 与浮层一致
5. 640px 下细点可点、无 preview
6. 新对话 → rail 隐藏；Esc/backdrop 不变
