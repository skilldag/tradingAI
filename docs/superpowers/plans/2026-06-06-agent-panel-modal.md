# Agent Panel Modal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 将全站 AI 浮层改为居中半透明 Glass Modal，放大输入区，z-index 高于源码最大化，Esc 优先关面板。

**Architecture:** 仅改 `agent-panel.css` / `agent-panel.js`；`strategy.html` 调整 Esc 冲突。控制台 Dock 不动。

**Tech Stack:** 原生 JS / CSS · 无后端变更

**Spec:** [2026-06-06-agent-panel-modal-design.md](../specs/2026-06-06-agent-panel-modal-design.md)

---

## 文件清单

| 操作 | 路径 |
|------|------|
| 修改 | `crquant/resources/ui/assets/agent-panel.css` |
| 修改 | `crquant/resources/ui/assets/agent-panel.js` |
| 修改 | `crquant/resources/ui/strategy.html` |

---

### Task 1: 居中 Glass Modal 样式

**Files:** `crquant/resources/ui/assets/agent-panel.css`

- [ ] **Step 1:** `#crq-agent-backdrop` → `z-index: 290`，`background: rgba(0,0,0,0.25)`
- [ ] **Step 2:** `#crq-agent-panel` → 移除右侧贴边布局；改为居中 + `z-index: 300` + `border-radius: 12px` + glass 背景与 blur
- [ ] **Step 3:** 尺寸 `min(720px, 92vw) × min(80vh, 680px)`；`#crq-agent-chatLog` 保持 `flex:1`
- [ ] **Step 4:** `#crq-agent-composer` → `min-height: 5rem`，`max-height: 14rem`
- [ ] **Step 5:** 更新 `@media (max-width: 640px)` 为居中窄屏尺寸（非 bottom sheet）

---

### Task 2: Esc 与 body 状态

**Files:** `crquant/resources/ui/assets/agent-panel.js`

- [ ] **Step 1:** `open()` 增加 `document.body.classList.add("crq-agent-open")`；`close()` 移除
- [ ] **Step 2:** 全局 `keydown` Esc：若 `state.panelOpen` 则 `close()` + `preventDefault`
- [ ] **Step 3:** `ensurePanelDom` 中 composer 改为 `rows="4"`

---

### Task 3: 最大化 Esc 冲突

**Files:** `crquant/resources/ui/strategy.html`

- [ ] **Step 1:** 现有 Esc 监听增加条件：`if (document.body.classList.contains("crq-agent-open")) return;` 再退最大化

---

### Task 4: 手动验证

- [ ] 策略页最大化 → AI 按钮 → 面板居中可见
- [ ] Esc 关面板 → 再 Esc 退最大化
- [ ] backdrop 点击关闭
- [ ] index / research 顶栏 AI 正常

**无集成测**（纯 UI CSS/JS；按 test.mdc 不为此加后端测）
