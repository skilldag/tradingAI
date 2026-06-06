# 移除绩效归因展示 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 从绩效 Tab 与顶栏版本实验面板移除 run 归因展示，归因仅在深度解读 Tab 保留。

**Architecture:** 纯前端三文件改动，删除 DOM 元素与渲染分支；后端 API 与 `ResearchRun.note` 不变。

**Tech Stack:** 静态 HTML/JS（`strategy.html`、`strategy-detail.js`、`strategy-version.js`）

**Spec:** [2026-06-06-remove-perf-attribution-design.md](../specs/2026-06-06-remove-perf-attribution-design.md)

---

### Task 1: 绩效 Tab 移除 `#perfRunNote`

**Files:**
- Modify: `crquant/resources/ui/strategy.html`
- Modify: `crquant/resources/ui/assets/strategy-detail.js`

- [ ] **Step 1: 删除 HTML 元素与 CSS**

在 `strategy.html` 删除：
```html
<p class="hint" id="perfRunNote" style="display:none;margin-top:0"></p>
```

删除内联样式 `.version-run-note { font-size: 0.82rem; }`（Task 2 一并处理亦可）。

- [ ] **Step 2: 移除 `loadPerformance` 的 note 参数**

`strategy.html` 中 `loadPerformance` 改为：
```javascript
await SD().loadRunPerformance(runId, {
  stats: document.getElementById("perfStats"),
  chart: document.getElementById("perfChart"),
  trades: document.getElementById("tradesTable"),
});
```

- [ ] **Step 3: 简化 `strategy-detail.js`**

删除 `loadRunPerformance` 内 note 分支（约 59–66 行）：
```javascript
// 删除整块：
if (els.note && runRes.run.note) { ... } else if (els.note) { ... }
```

- [ ] **Step 4: 手动验证**

打开 `/strategy?id=…`，选有 note 的 run，确认绩效 Tab KPI 下方无归因文字。

- [ ] **Step 5: Commit**

```bash
git add crquant/resources/ui/strategy.html crquant/resources/ui/assets/strategy-detail.js
git commit -m "fix(ui): remove run note from perf tab"
```

---

### Task 2: 版本实验面板移除归因行

**Files:**
- Modify: `crquant/resources/ui/assets/strategy-version.js`
- Modify: `crquant/resources/ui/strategy.html`（`.version-run-note` CSS）

- [ ] **Step 1: 简化 `renderRunRows`**

`strategy-version.js` 改为仅渲染 meta 行：
```javascript
return `<button type="button" class="version-run-row${active}" data-run-id="${esc(r.id)}">
  <span class="version-run-meta">${dt} · ${kpi}</span>
</button>`;
```

删除 `note` 变量与 `<span class="version-run-note">`。

- [ ] **Step 2: 删除无用 CSS**

`strategy.html` 删除 `.version-run-note { font-size: 0.82rem; }`。

- [ ] **Step 3: 手动验证**

切换版本 chip，确认实验面板每行仅「日期 · 夏普」，无「无归因」或 excerpt。

- [ ] **Step 4: Commit**

```bash
git add crquant/resources/ui/assets/strategy-version.js crquant/resources/ui/strategy.html
git commit -m "fix(ui): remove attribution excerpt from version runs panel"
```

---

### Task 3: 回归检查

- [ ] **Step 1: 深度解读 Tab**

确认「本版实验归因」textarea 仍可编辑、保存、Markdown 预览。

- [ ] **Step 2: 发布校验**

未填归因时发布按钮提示「请填写本版说明与实验归因」仍生效。

- [ ] **Step 3: 复制分析上下文**

确认剪贴板内容仍含 run note 段落。
