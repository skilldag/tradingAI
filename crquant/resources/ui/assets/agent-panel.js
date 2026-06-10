(function () {
  "use strict";

  const state = {
    currentScopeKey: "global",
    chatTurns: [],
    busy: false,
    panelOpen: false,
    dock: null,
    hintApplied: false,
  };

  function api(path, opts) {
    return fetch(path, opts).then((r) => r.json());
  }

  function resolveScope() {
    const ctx = window.CrqAgentContext;
    if (ctx && ctx.scopeKey) return ctx.scopeKey;
    const path = (location.pathname || "").replace(/\/$/, "") || "/";
    if (path === "/strategy" || path === "/strategy.html") {
      const id = new URLSearchParams(location.search).get("id");
      if (id) return "strategy:" + id;
    }
    return "global";
  }

  function scopeLabel(key) {
    if (key.startsWith("strategy:")) {
      const id = key.slice("strategy:".length);
      const title = (window.CrqAgentContext && window.CrqAgentContext.strategyTitle) || id;
      return "策略 · " + title;
    }
    return "通用";
  }

  function chatLogEl() {
    if (state.dock && state.dock.chatLog) return state.dock.chatLog;
    return document.getElementById("crq-agent-chatLog");
  }

  function getChatScroll() {
    const raw = chatLogEl();
    if (!raw) return null;
    const ui = window.CrqChatUi;
    if (!ui) return raw;
    const shell = ui.ensureShell(raw);
    return shell ? shell.scrollEl : raw;
  }

  function composerEl() {
    if (state.dock && state.dock.composer) return state.dock.composer;
    return document.getElementById("crq-agent-composer");
  }

  function setBusy(v) {
    state.busy = v;
    if (state.dock && state.dock.setBusy) state.dock.setBusy(v);
    const send = document.getElementById("crq-agent-send");
    if (send) send.disabled = v;
  }

  function scrollChatLog() {
    const ui = window.CrqChatUi;
    const scroll = getChatScroll();
    if (ui && scroll) ui.scrollToBottom(scroll);
    else if (scroll) scroll.scrollTop = scroll.scrollHeight;
  }

  function renderChatLog(extraClass) {
    const ui = window.CrqChatUi;
    const scroll = getChatScroll();
    if (!scroll) return;
    if (ui) ui.render(scroll, state.chatTurns, { extraClass: extraClass || "" });
    else scroll.innerHTML = '<div class="crq-chat-hint">输入问题后发送…</div>';
  }

  function appendSseEvent(liveState, event, data) {
    if (event === "thinking") {
      if (data.replace && data.content != null) liveState.thinking = data.content;
      else if (data.delta) liveState.thinking = (liveState.thinking || "") + data.delta;
      else if (data.content) liveState.thinking = (liveState.thinking || "") + data.content;
    } else if (event === "tool_call") {
      (data.tool_calls || []).forEach((tc) => liveState.tools.push(tc.name || "tool"));
    } else if (event === "content_delta" && data.delta) {
      liveState.answer = (liveState.answer || "") + data.delta;
    } else if (event === "conversation_done") {
      liveState.done = data;
    } else if (event === "error") {
      liveState.error = data.message || "error";
    }
  }

  function renderLiveAssistant(liveState) {
    const ui = window.CrqChatUi;
    const scroll = getChatScroll();
    if (!scroll) return;
    if (ui) ui.renderLive(scroll, liveState);
  }

  function updateScopeTitle() {
    const t = document.getElementById("crq-agent-scope-title");
    if (t) t.textContent = scopeLabel(state.currentScopeKey);
  }

  function maybePrefillHint() {
    const comp = composerEl();
    if (!comp || comp.value.trim() || state.hintApplied) return;
    const ctx = window.CrqAgentContext;
    if (!ctx || !ctx.hint) return;
    if (state.currentScopeKey.startsWith("strategy:")) {
      comp.value = ctx.hint;
      state.hintApplied = true;
    }
  }

  async function activateScope(scopeKey) {
    state.currentScopeKey = scopeKey;
    const res = await api("/api/agent/session/scope", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ scopeKey }),
    });
    if (res.ok === false) throw new Error(res.error || "scope failed");
    state.chatTurns = res.turns || [];
    renderChatLog();
    updateScopeTitle();
    if (state.panelOpen) maybePrefillHint();
    await loadPending();
    return res;
  }

  async function resetScope() {
    if (state.busy) return;
    setBusy(true);
    try {
      await api("/api/agent/session/reset", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ scopeKey: state.currentScopeKey }),
      });
      state.chatTurns = [];
      state.hintApplied = false;
      await activateScope(state.currentScopeKey);
      maybePrefillHint();
    } finally {
      setBusy(false);
    }
  }

  async function loadPending() {
    const bar = document.getElementById("crq-agent-pending");
    const list = document.getElementById("crq-agent-pending-list");
    if (!bar || !list) return;
    try {
      const s = await api("/api/state");
      const items = (s && s.pending) || [];
      if (!items.length) {
        bar.classList.remove("show");
        list.innerHTML = "";
        return;
      }
      bar.classList.add("show");
      list.innerHTML = "";
      items.forEach((p) => {
        const div = document.createElement("div");
        div.className = "crq-agent-pending-item";
        div.innerHTML = "<span>" + (p.summary || "") + " <code>" + p.id + "</code></span>";
        const ok = document.createElement("button");
        ok.textContent = "确认";
        ok.className = "primary";
        ok.onclick = () => confirmPending(p.id, p);
        const no = document.createElement("button");
        no.textContent = "拒绝";
        no.onclick = () => rejectPending(p.id);
        div.appendChild(ok);
        div.appendChild(no);
        list.appendChild(div);
      });
    } catch (_) {}
  }

  async function confirmPending(id, pending) {
    if (state.busy) return;
    setBusy(true);
    try {
      const res = await api("/api/confirm", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ pendingId: id }),
      });
      await loadPending();
      if (res.ok) {
        const sid =
          (pending && pending.payload && pending.payload.strategyId) ||
          (state.currentScopeKey.startsWith("strategy:")
            ? state.currentScopeKey.slice("strategy:".length)
            : null);
        if (sid) {
          window.dispatchEvent(
            new CustomEvent("crquant:strategy-updated", { detail: { strategyId: sid } })
          );
        }
      }
      if (state.dock && state.dock.onAfterSend) await state.dock.onAfterSend(res);
    } finally {
      setBusy(false);
    }
  }

  async function rejectPending(id) {
    await api("/api/reject", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ pendingId: id }),
    });
    await loadPending();
    if (state.dock && state.dock.onAfterSend) await state.dock.onAfterSend();
  }

  async function sendChat() {
    const comp = composerEl();
    if (!comp) return;
    const msg = comp.value.trim();
    if (!msg || state.busy) return;
    if (state.dock && state.dock.onBeforeSend) state.dock.onBeforeSend();
    comp.value = "";
    state.chatTurns.push({ role: "user", content: msg });
    setBusy(true);
    renderChatLog();
    const liveState = { thinking: "", tools: [], answer: "", done: null, error: null };
    renderLiveAssistant(liveState);
    try {
      const res = await fetch("/api/agent/chat/stream", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ message: msg, scopeKey: state.currentScopeKey }),
      });
      if (!res.ok) {
        let errMsg = res.statusText;
        try {
          const err = await res.json();
          if (err.error) errMsg = err.error;
        } catch (_) {}
        throw new Error(errMsg);
      }
      const reader = res.body.getReader();
      const dec = new TextDecoder();
      let buf = "";
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buf += dec.decode(value, { stream: true });
        const parts = buf.split("\n\n");
        buf = parts.pop() || "";
        for (const block of parts) {
          if (!block.trim()) continue;
          let ev = "message";
          let dataLine = "";
          block.split("\n").forEach((line) => {
            if (line.startsWith("event:")) ev = line.slice(6).trim();
            if (line.startsWith("data:")) dataLine = line.slice(5).trim();
          });
          if (!dataLine) continue;
          const data = JSON.parse(dataLine);
          appendSseEvent(liveState, ev, data);
          if (liveState.error) throw new Error(liveState.error);
          renderLiveAssistant(liveState);
        }
      }
      const d = liveState.done;
      if (d) {
        state.chatTurns.push({
          role: "assistant",
          content: d.content || liveState.answer || "(无回复)",
          reasoningContent: d.thinking || liveState.thinking || "",
        });
      }
      renderChatLog();
      await activateScope(state.currentScopeKey);
      await loadPending();
      if (state.dock && state.dock.onAfterSend) await state.dock.onAfterSend();
    } catch (e) {
      state.chatTurns.pop();
      renderChatLog();
      const ui = window.CrqChatUi;
      const scroll = getChatScroll();
      if (ui && scroll) ui.renderHint(scroll, '<div class="crq-chat-hint">错误: ' + e.message + "</div>");
      else if (scroll) scroll.innerHTML = '<div class="crq-chat-hint">错误: ' + e.message + "</div>";
    } finally {
      setBusy(false);
    }
  }

  function ensurePanelDom() {
    if (document.getElementById("crq-agent-panel")) return;
    const wrap = document.createElement("div");
    wrap.innerHTML =
      '<div id="crq-agent-backdrop" aria-hidden="true"></div>' +
      '<aside id="crq-agent-panel" aria-label="AI 对话">' +
      '<div class="crq-agent-head">' +
      '<span class="crq-agent-title" id="crq-agent-scope-title">通用</span>' +
      '<button type="button" id="crq-agent-new">新对话</button>' +
      '<button type="button" id="crq-agent-close">关闭</button>' +
      "</div>" +
      '<div id="crq-agent-pending"><strong>待确认</strong><div id="crq-agent-pending-list"></div></div>' +
      '<div id="crq-agent-chatLog"><div class="crq-agent-hint">输入问题后发送…</div></div>' +
      '<div class="crq-agent-composer-wrap">' +
      '<textarea id="crq-agent-composer" rows="4" placeholder="与 Agent 对话…"></textarea>' +
      '<button type="button" class="primary" id="crq-agent-send">发送</button>' +
      "</div></aside>";
    document.body.appendChild(wrap.firstElementChild);
    document.body.appendChild(wrap.lastElementChild);
    document.getElementById("crq-agent-backdrop").onclick = close;
    document.getElementById("crq-agent-close").onclick = close;
    document.getElementById("crq-agent-send").onclick = () => sendChat();
    document.getElementById("crq-agent-new").onclick = () => resetScope();
    document.getElementById("crq-agent-composer").addEventListener("keydown", (e) => {
      if (e.key === "Enter" && !e.shiftKey) {
        e.preventDefault();
        sendChat();
      }
    });
  }

  async function open() {
    ensurePanelDom();
    state.panelOpen = true;
    state.dock = null;
    state.hintApplied = false;
    if (typeof window.setDockExpanded === "function") window.setDockExpanded(false, false);
    const scopeKey = resolveScope();
    await activateScope(scopeKey);
    maybePrefillHint();
    document.getElementById("crq-agent-backdrop").classList.add("open");
    document.getElementById("crq-agent-panel").classList.add("open");
    document.body.classList.add("crq-agent-open");
    composerEl().focus();
  }

  function close() {
    state.panelOpen = false;
    document.getElementById("crq-agent-backdrop")?.classList.remove("open");
    document.getElementById("crq-agent-panel")?.classList.remove("open");
    document.body.classList.remove("crq-agent-open");
  }

  function bindDock(opts) {
    let chatLog = opts.chatLog;
    if (chatLog && window.CrqChatUi) {
      const shell = window.CrqChatUi.ensureShell(chatLog);
      if (shell) chatLog = shell.shellEl;
    }
    state.dock = {
      chatLog: chatLog,
      composer: opts.composer,
      sendBtn: opts.sendBtn,
      newBtn: opts.newBtn,
      getScope: opts.getScope || (() => "global"),
      onBeforeSend: opts.onBeforeSend,
      onAfterSend: opts.onAfterSend,
      setBusy: opts.setBusy,
    };
    if (opts.newBtn) opts.newBtn.onclick = () => resetScope();
    state.currentScopeKey = state.dock.getScope();
  }

  async function loadDockSession() {
    if (!state.dock) return;
    state.hintApplied = false;
    await activateScope(state.dock.getScope());
  }

  function watchContext() {
    let last = resolveScope();
    setInterval(() => {
      const sk = resolveScope();
      if (sk === last) return;
      last = sk;
      if (state.panelOpen) {
        state.hintApplied = false;
        activateScope(sk).catch(console.error);
      } else if (state.dock) {
        state.hintApplied = false;
        activateScope(state.dock.getScope()).catch(console.error);
      }
    }, 600);
  }

  function init() {
    ensurePanelDom();
    const chatLog = document.getElementById("crq-agent-chatLog");
    if (chatLog && window.CrqChatUi) window.CrqChatUi.ensureShell(chatLog);
    watchContext();
    document.addEventListener("keydown", (e) => {
      if (e.key !== "Escape" || !state.panelOpen) return;
      e.preventDefault();
      e.stopPropagation();
      close();
    }, true);
  }

  window.CrqAgentPanel = {
    init,
    open,
    close,
    bindDock,
    resolveScope,
    activateScope,
    sendChat,
    resetScope,
    loadDockSession,
    loadPending,
    getScopeKey: () => state.currentScopeKey,
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
