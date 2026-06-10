# Agent Chat UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 全站 Agent 对话改为 DeepSeek 式左右气泡 + 左侧问题导航轨，通过共享 `CrqChatUi` 模块统一浮层与 Dock。

**Architecture:** 新增 `agent-chat-ui.js/css` 负责 DOM shell、气泡渲染、nav rail 与跳转；`agent-panel.js` 与 `index.html` 仅保留会话/SSE 逻辑并调用 `CrqChatUi`。`nav.js` 全站注入 chat-ui 资源。

**Tech Stack:** 原生 JS / CSS · 无后端变更

**Spec:** [2026-06-06-agent-chat-ui-design.md](../specs/2026-06-06-agent-chat-ui-design.md) · OpenSpec: `openspec/changes/feat-agent-chat-ui/`

---

## 文件清单

| 操作 | 路径 |
|------|------|
| 新增 | `crquant/resources/ui/assets/agent-chat-ui.js` |
| 新增 | `crquant/resources/ui/assets/agent-chat-ui.css` |
| 修改 | `crquant/resources/ui/assets/nav.js` |
| 修改 | `crquant/resources/ui/assets/agent-panel.js` |
| 修改 | `crquant/resources/ui/assets/agent-panel.css` |
| 修改 | `crquant/resources/ui/index.html` |

---

### Task 1: agent-chat-ui.css

**Files:** Create `crquant/resources/ui/assets/agent-chat-ui.css`

- [ ] **Step 1:** 添加 shell 与 scroll 布局

```css
.crq-chat-shell {
  display: flex;
  flex-direction: row;
  flex: 1;
  min-height: 0;
  position: relative;
}
.crq-chat-nav-rail {
  flex: 0 0 20px;
  position: relative;
  align-self: stretch;
}
.crq-chat-scroll {
  flex: 1;
  overflow-y: auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding: 0.5rem 0.75rem 0.5rem 0.25rem;
}
```

- [ ] **Step 2:** 气泡样式（user 右、assistant 左）

```css
.crq-chat-turn.user {
  align-self: flex-end;
  max-width: 85%;
  padding: 0.5rem 0.75rem;
  border-radius: 12px 12px 4px 12px;
  background: rgba(61, 139, 253, 0.92);
  color: #fff;
  white-space: pre-wrap;
  word-break: break-word;
}
.crq-chat-turn.assistant {
  align-self: flex-start;
  max-width: 92%;
  padding: 0.5rem 0.75rem;
  border-radius: 12px 12px 12px 4px;
  background: #1e2838;
  color: #e7ecf3;
  white-space: pre-wrap;
  word-break: break-word;
}
```

- [ ] **Step 3:** nav rail、preview、窄屏

```css
.crq-nav-dot {
  position: absolute;
  left: 50%;
  width: 6px;
  height: 6px;
  margin-left: -3px;
  border-radius: 50%;
  background: rgba(139, 156, 179, 0.5);
  cursor: pointer;
  transition: background 0.15s;
}
.crq-nav-dot:hover { background: #3d8bfd; }
.crq-nav-dot-active { background: #3d8bfd; box-shadow: 0 0 0 2px rgba(61,139,253,0.35); }
.crq-nav-preview {
  display: none;
  position: fixed;
  z-index: 400;
  min-width: 180px;
  max-width: 260px;
  padding: 0.4rem 0.5rem;
  background: rgba(26, 35, 50, 0.96);
  border: 1px solid rgba(255,255,255,0.1);
  border-radius: 8px;
  font-size: 0.75rem;
  color: #c5d0de;
  pointer-events: auto;
}
.crq-nav-preview-item {
  padding: 0.25rem 0;
  cursor: pointer;
  border-bottom: 1px solid rgba(255,255,255,0.06);
}
.crq-nav-preview-item:last-child { border-bottom: none; }
.crq-nav-preview-item:hover { color: #fff; }
@media (max-width: 640px) {
  .crq-chat-nav-rail { flex: 0 0 12px; }
  .crq-nav-dot { width: 5px; height: 5px; margin-left: -2.5px; }
}
```

---

### Task 2: agent-chat-ui.js 核心

**Files:** Create `crquant/resources/ui/assets/agent-chat-ui.js`

- [ ] **Step 1:** `ensureShell` — 若 container 已是 shell 则返回；否则包裹

```javascript
(function () {
  "use strict";
  const PREVIEW_RADIUS = 2;
  const SNIPPET_LEN = 48;
  const ACTIVE_MS = 2000;

  function snippet(text) {
    const s = (text || "").replace(/\s+/g, " ").trim();
    return s.length <= SNIPPET_LEN ? s : s.slice(0, SNIPPET_LEN) + "…";
  }

  function ensureShell(containerEl) {
    if (!containerEl) return null;
    if (containerEl.classList.contains("crq-chat-scroll")) {
      return {
        shellEl: containerEl.closest(".crq-chat-shell"),
        scrollEl: containerEl,
        railEl: containerEl.closest(".crq-chat-shell")?.querySelector(".crq-chat-nav-rail"),
      };
    }
    const shell = document.createElement("div");
    shell.className = "crq-chat-shell";
    const rail = document.createElement("div");
    rail.className = "crq-chat-nav-rail";
    rail.setAttribute("aria-hidden", "true");
    const scroll = document.createElement("div");
    scroll.className = "crq-chat-scroll";
    containerEl.replaceWith(shell);
    shell.appendChild(rail);
    shell.appendChild(scroll);
    return { shellEl: shell, scrollEl: scroll, railEl: rail };
  }
  // ... export at end
})();
```

- [ ] **Step 2:** `render(scrollEl, turns, opts)` — 渲染 turns + syncNavRail

```javascript
  function renderTurn(scrollEl, turn, userIndex) {
    const d = document.createElement("div");
    d.className = "crq-chat-turn " + turn.role;
    if (turn.role === "user") {
      d.id = "crq-turn-" + userIndex;
      d.dataset.turnIndex = String(userIndex);
    }
    const body = document.createElement("div");
    body.className = "crq-chat-body";
    body.textContent = turn.content || "";
    d.appendChild(body);
    if (turn.role === "assistant" && turn.reasoningContent) {
      const det = document.createElement("details");
      det.className = "crq-reasoning";
      det.innerHTML = "<summary>思考过程</summary>";
      det.appendChild(document.createTextNode(turn.reasoningContent));
      d.insertBefore(det, body);
    }
    scrollEl.appendChild(d);
  }

  function render(scrollEl, turns, opts) {
    if (!scrollEl) return;
    scrollEl.innerHTML = "";
    const list = turns || [];
    if (!list.length && !(opts && opts.extraClass)) {
      scrollEl.innerHTML = '<div class="crq-chat-hint">输入问题后发送…</div>';
      syncNavRail(scrollEl);
      return;
    }
    let userIdx = 0;
    list.forEach((t) => {
      if (t.role === "user") renderTurn(scrollEl, t, userIdx++);
      else renderTurn(scrollEl, t, userIdx);
    });
    if (opts && opts.extraClass) {
      const d = document.createElement("div");
      d.className = "crq-chat-turn assistant " + opts.extraClass;
      d.textContent = "思考中…";
      scrollEl.appendChild(d);
    }
    syncNavRail(scrollEl);
    if (!(opts && opts.noScroll)) scrollToBottom(scrollEl);
  }
```

- [ ] **Step 3:** `renderLive` + `syncNavRail` + `jumpToTurn` + preview hover

```javascript
  function renderLive(scrollEl, liveState) {
    if (!scrollEl) return;
    let live = scrollEl.querySelector(".crq-chat-live");
    if (!live) {
      live = document.createElement("div");
      live.className = "crq-chat-turn assistant crq-chat-live";
      scrollEl.appendChild(live);
    }
    live.innerHTML = "";
    if (liveState.thinking) {
      const th = document.createElement("div");
      th.className = "crq-reasoning-live";
      th.textContent = liveState.thinking;
      live.appendChild(th);
    }
    if (liveState.tools && liveState.tools.length) {
      const tl = document.createElement("div");
      tl.className = "crq-live-tools";
      liveState.tools.forEach((name) => {
        const row = document.createElement("div");
        row.textContent = "调用 " + name + "…";
        tl.appendChild(row);
      });
      live.appendChild(tl);
    }
    const ans = document.createElement("div");
    ans.className = "crq-chat-body";
    ans.textContent = liveState.answer || "";
    live.appendChild(ans);
    scrollToBottom(scrollEl);
  }

  function syncNavRail(scrollEl) {
    const shell = scrollEl.closest(".crq-chat-shell");
    const rail = shell?.querySelector(".crq-chat-nav-rail");
    if (!rail) return;
    rail.innerHTML = "";
    const userTurns = scrollEl.querySelectorAll('.crq-chat-turn.user[id^="crq-turn-"]');
    if (!userTurns.length) { rail.style.display = "none"; return; }
    rail.style.display = "";
    const scrollH = scrollEl.scrollHeight || 1;
    const railH = rail.clientHeight || scrollEl.clientHeight;
    const questions = Array.from(userTurns).map((el, i) => ({
      el, index: i,
      text: el.querySelector(".crq-chat-body")?.textContent || "",
    }));
    questions.forEach(({ el, index }) => {
      const dot = document.createElement("button");
      dot.type = "button";
      dot.className = "crq-nav-dot";
      dot.dataset.turn = String(index);
      dot.setAttribute("aria-label", "跳转到问题 " + (index + 1));
      dot.style.top = ((el.offsetTop / scrollH) * railH) + "px";
      dot.onclick = () => jumpToTurn(scrollEl, index);
      if (window.matchMedia("(min-width: 641px)").matches) {
        dot.onmouseenter = (e) => showPreview(rail, questions, index, e);
        dot.onmouseleave = hidePreview;
      }
      rail.appendChild(dot);
    });
  }

  function jumpToTurn(scrollEl, index) {
    const target = scrollEl.querySelector("#crq-turn-" + index);
    if (!target) return;
    target.scrollIntoView({ behavior: "smooth", block: "start" });
    const rail = scrollEl.closest(".crq-chat-shell")?.querySelector(".crq-chat-nav-rail");
    const dot = rail?.querySelector('.crq-nav-dot[data-turn="' + index + '"]');
    if (dot) {
      dot.classList.add("crq-nav-dot-active");
      setTimeout(() => dot.classList.remove("crq-nav-dot-active"), ACTIVE_MS);
    }
  }

  window.CrqChatUi = { ensureShell, render, renderLive, scrollToBottom, syncNavRail, jumpToTurn };
})();
```

- [ ] **Step 4:** 实现 `showPreview` / `hidePreview`（fixed 定位，±2 条问题）；`ResizeObserver` 监听 scrollEl 重算 dot 位置

---

### Task 3: nav.js 注入

**Files:** Modify `crquant/resources/ui/assets/nav.js`

- [ ] **Step 1:** 在 `agent-panel.css` 之前插入 chat-ui css
- [ ] **Step 2:** 在 `agent-panel.js` 之前插入 chat-ui js（顺序：chat-ui.js → agent-panel.js）

```javascript
  const chatUiCss = document.createElement("link");
  chatUiCss.rel = "stylesheet";
  chatUiCss.href = "/assets/agent-chat-ui.css";
  document.head.appendChild(chatUiCss);

  const chatUiJs = document.createElement("script");
  chatUiJs.src = "/assets/agent-chat-ui.js";
  document.body.appendChild(chatUiJs);
  // panelJs 需在 chatUiJs onload 后加载，或串行 append
```

---

### Task 4: agent-panel.js 接入

**Files:** Modify `crquant/resources/ui/assets/agent-panel.js`

- [ ] **Step 1:** 添加 helper `getChatUi()` 返回 `{ scrollEl, railEl }`

```javascript
  function getChatScroll() {
    const raw = chatLogEl();
    if (!raw) return null;
    const ui = window.CrqChatUi;
    if (!ui) return raw;
    const shell = ui.ensureShell(raw);
    return shell ? shell.scrollEl : raw;
  }
```

- [ ] **Step 2:** 替换 `renderChatLog` 为 `CrqChatUi.render(getChatScroll(), state.chatTurns, { extraClass })`
- [ ] **Step 3:** 替换 `renderLiveAssistant` 为 `CrqChatUi.renderLive(getChatScroll(), liveState)`
- [ ] **Step 4:** `ensurePanelDom` 中 `#crq-agent-chatLog` 保持 id，首次 open 时 `ensureShell` 包裹
- [ ] **Step 5:** `scrollChatLog` 改调 `CrqChatUi.scrollToBottom(getChatScroll())`
- [ ] **Step 6:** `bindDock` — 对 `opts.chatLog` 调用 `ensureShell`，存 `scrollEl`

---

### Task 5: agent-panel.css 清理

**Files:** Modify `crquant/resources/ui/assets/agent-panel.css`

- [ ] **Step 1:** `#crq-agent-chatLog` 改为 shell 容器样式：`flex:1; min-height:0; display:flex`（滚动交给 `.crq-chat-scroll`）
- [ ] **Step 2:** 删除 `.crq-agent-turn`、`.crq-agent-live-thinking` 等已由 chat-ui 接管的规则

---

### Task 6: index.html Dock 接入

**Files:** Modify `crquant/resources/ui/index.html`

- [ ] **Step 1:** 删除 inline `.chat-turn` / `.chat-live-*` 样式（保留 `#chatLog` 容器高度约束改到 `.crq-chat-shell`）
- [ ] **Step 2:** 删除 `renderChatLog`、`renderLiveAssistant`（若存在）、`scrollChatLog` 本地实现
- [ ] **Step 3:** 改为调用 `CrqChatUi`：

```javascript
    function getDockScroll() {
      const ui = window.CrqChatUi;
      const shell = ui.ensureShell($("chatLog"));
      return shell.scrollEl;
    }
    function renderChatLog(extraClass) {
      window.CrqChatUi.render(getDockScroll(), chatTurns, { extraClass });
    }
```

- [ ] **Step 4:** SSE live 路径改 `CrqChatUi.renderLive(getDockScroll(), liveState)`
- [ ] **Step 5:** `bindDock` 传 `getDockScroll()` 或 wrapper 初始化后的 scroll 节点
- [ ] **Step 6:** Plan Tab 写 `$("chatLog")` hint 的路径改为 `getDockScroll().innerHTML = ...`（勿破坏 shell）

---

### Task 7: 手动验证 + OpenSpec 勾选

- [ ] 浮层 3 问 + nav preview + 跳转
- [ ] 流式 thinking 展开/折叠
- [ ] Dock 一致
- [ ] 640px 无 preview
- [ ] 更新 `openspec/changes/feat-agent-chat-ui/tasks.md` 全部 `[x]`

**无集成测**（纯 UI；按 test.mdc 不为此加后端测）
