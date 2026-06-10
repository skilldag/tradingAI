# Agent 浮层居中模态设计

**目标**：全站 AI 浮层改为居中、半透明 Glass Modal；输入区更大；最大化源码时仍可弹出；模态占焦点（A 方案）。

**依赖**：[2026-06-06-agent-panel-scope-design.md](./2026-06-06-agent-panel-scope-design.md)

---

## 决策

| 维度 | 选择 |
|------|------|
| 交互 | A：视觉半透明，模态占焦点；点遮罩 / Esc 关闭，不可穿透操作编辑器 |
| 布局 | 居中模态，替代现有右侧抽屉 |
| 范围 | 仅 `#crq-agent-panel` 浮层；控制台底部 Dock 不变 |
| z-index | backdrop 290、panel 300；高于源码最大化 200 |

---

## 问题根因

- 源码最大化 `.source-layout.maximized` 为 `z-index: 200`
- 浮层 `#crq-agent-backdrop` 150、`#crq-agent-panel` 160 → 被盖住
- 右侧抽屉宽 420px，composer `max-height: 8rem` 偏小

---

## 布局

```
z-index 300  #crq-agent-panel
z-index 290  #crq-agent-backdrop
z-index 200  .source-layout.maximized
```

面板：

- `position: fixed; left: 50%; top: 50%; transform: translate(-50%, -50%)`
- `width: min(720px, 92vw)`；`height: min(80vh, 680px)`
- `display: flex; flex-direction: column; border-radius: 12px`
- 移动端：`width: 94vw`；`height: min(85vh, 600px)`

结构不变：head / pending / chatLog(flex:1) / composer-wrap。

---

## 视觉

| 元素 | 样式 |
|------|------|
| Backdrop | `rgba(0,0,0,0.25)`，点击关闭 |
| Panel | `background: rgba(26,35,50,0.88)` + `backdrop-filter: blur(8px)` |
| 边框 | `1px solid rgba(255,255,255,0.08)` + 轻阴影 |

---

## 输入区

- `#crq-agent-composer`：`min-height: 5rem`，`max-height: 14rem`，HTML `rows="4"`
- composer-wrap 与发送按钮垂直居中或底对齐

---

## 交互

| 操作 | 行为 |
|------|------|
| backdrop 点击 | `CrqAgentPanel.close()` |
| Esc | 面板打开 → 关面板；面板关闭且最大化 → 退最大化 |
| open | `body.crq-agent-open`；focus composer |
| close | 移除 `body.crq-agent-open` |

Esc 统一在 `agent-panel.js` 注册；`strategy.html` 最大化 Esc 需检测 `body.crq-agent-open` 或 `state.panelOpen`。

---

## 改动文件

| 文件 | 变更 |
|------|------|
| `crquant/resources/ui/assets/agent-panel.css` | 居中模态、glass、composer 尺寸、z-index |
| `crquant/resources/ui/assets/agent-panel.js` | Esc、body class、composer rows |
| `crquant/resources/ui/strategy.html` | Esc 与浮层优先级（若仍本地监听） |

**不改**：`index.html` Dock、`nav.js` 注入逻辑、后端 API。

---

## 易错点

- Esc 冲突：浮层与最大化同时存在时，先关浮层
- `backdrop-filter` 旧浏览器降级：无 blur 仍可用半透明背景
- 打开浮层时 `setDockExpanded(false)` 已有，保持

---

## 验证（手动）

1. 策略页 → 最大化 → 点 AI → 居中面板可见、可输入
2. Esc → 关面板；再 Esc → 退最大化
3. 点 backdrop → 关面板
4. 非策略页顶栏 AI / ⌘K → 同样居中大窗
5. 控制台 Dock 展开形态不受影响
