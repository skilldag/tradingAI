(function () {
  "use strict";

  const PREVIEW_RADIUS = 2;
  const SNIPPET_LEN = 48;
  const ACTIVE_MS = 2000;
  const observers = new WeakMap();
  let previewEl = null;
  let previewHideTimer = null;

  function snippet(text) {
    const s = (text || "").replace(/\s+/g, " ").trim();
    return s.length <= SNIPPET_LEN ? s : s.slice(0, SNIPPET_LEN) + "…";
  }

  function ensurePreviewEl() {
    if (previewEl) return previewEl;
    previewEl = document.createElement("div");
    previewEl.className = "crq-nav-preview";
    previewEl.addEventListener("mouseenter", () => {
      if (previewHideTimer) {
        clearTimeout(previewHideTimer);
        previewHideTimer = null;
      }
    });
    previewEl.addEventListener("mouseleave", hidePreview);
    document.body.appendChild(previewEl);
    return previewEl;
  }

  function hidePreview() {
    previewHideTimer = setTimeout(() => {
      if (previewEl) previewEl.classList.remove("show");
    }, 120);
  }

  function showPreview(scrollEl, questions, centerIndex, anchorRect) {
    if (!window.matchMedia("(min-width: 641px)").matches) return;
    const box = ensurePreviewEl();
    box.innerHTML = "";
    const start = Math.max(0, centerIndex - PREVIEW_RADIUS);
    const end = Math.min(questions.length - 1, centerIndex + PREVIEW_RADIUS);
    for (let i = start; i <= end; i++) {
      const item = document.createElement("div");
      item.className = "crq-nav-preview-item" + (i === centerIndex ? " is-center" : "");
      item.textContent = snippet(questions[i].text);
      item.onclick = (e) => {
        e.stopPropagation();
        jumpToTurn(scrollEl, i);
        hidePreview();
      };
      box.appendChild(item);
    }
    box.classList.add("show");
    const top = anchorRect.top + anchorRect.height / 2 - 8;
    const left = anchorRect.right + 8;
    box.style.top = Math.max(8, top) + "px";
    box.style.left = left + "px";
  }

  function ensureShell(containerEl) {
    if (!containerEl) return null;
    const existingShell = containerEl.closest(".crq-chat-shell");
    if (existingShell) {
      return {
        shellEl: existingShell,
        scrollEl: existingShell.querySelector(".crq-chat-scroll"),
        railEl: existingShell.querySelector(".crq-chat-nav-rail"),
      };
    }
    if (containerEl.classList.contains("crq-chat-shell")) {
      return {
        shellEl: containerEl,
        scrollEl: containerEl.querySelector(".crq-chat-scroll"),
        railEl: containerEl.querySelector(".crq-chat-nav-rail"),
      };
    }
    const parent = containerEl.parentNode;
    if (!parent) return null;
    const shell = document.createElement("div");
    shell.className = "crq-chat-shell";
    if (containerEl.id) shell.id = containerEl.id;
    const rail = document.createElement("div");
    rail.className = "crq-chat-nav-rail";
    rail.setAttribute("aria-hidden", "true");
    const scroll = document.createElement("div");
    scroll.className = "crq-chat-scroll";
    while (containerEl.firstChild) scroll.appendChild(containerEl.firstChild);
    parent.replaceChild(shell, containerEl);
    shell.appendChild(rail);
    shell.appendChild(scroll);
    observeScroll(scroll);
    return { shellEl: shell, scrollEl: scroll, railEl: rail };
  }

  function observeScroll(scrollEl) {
    if (!scrollEl || observers.has(scrollEl)) return;
    const ro = new ResizeObserver(() => syncNavRail(scrollEl));
    ro.observe(scrollEl);
    observers.set(scrollEl, ro);
  }

  function scrollToBottom(scrollEl) {
    if (!scrollEl) return;
    scrollEl.scrollTop = scrollEl.scrollHeight;
  }

  function renderTurn(scrollEl, turn, userIndex) {
    const d = document.createElement("div");
    d.className = "crq-chat-turn " + turn.role;
    if (turn.role === "user") {
      d.id = "crq-turn-" + userIndex;
      d.dataset.turnIndex = String(userIndex);
    }
    if (turn.role === "assistant" && turn.reasoningContent) {
      const det = document.createElement("details");
      det.className = "crq-reasoning";
      det.innerHTML = "<summary>思考过程</summary>";
      det.appendChild(document.createTextNode(turn.reasoningContent));
      d.appendChild(det);
    }
    const body = document.createElement("div");
    body.className = "crq-chat-body";
    body.textContent = turn.content || "";
    d.appendChild(body);
    if (turn.toolCalls && turn.toolCalls.length) {
      const tl = document.createElement("div");
      tl.className = "crq-live-tools";
      turn.toolCalls.forEach((tc) => {
        const row = document.createElement("div");
        row.textContent = "调用 " + (tc.name || "tool");
        tl.appendChild(row);
      });
      d.appendChild(tl);
    }
    scrollEl.appendChild(d);
  }

  function collectQuestions(scrollEl) {
    return Array.from(scrollEl.querySelectorAll('.crq-chat-turn.user[id^="crq-turn-"]')).map((el, i) => ({
      el,
      index: i,
      text: el.querySelector(".crq-chat-body")?.textContent || "",
    }));
  }

  function syncNavRail(scrollEl) {
    const shell = scrollEl?.closest(".crq-chat-shell");
    const rail = shell?.querySelector(".crq-chat-nav-rail");
    if (!rail || !scrollEl) return;
    rail.innerHTML = "";
    const questions = collectQuestions(scrollEl);
    if (!questions.length) {
      rail.style.display = "none";
      return;
    }
    rail.style.display = "";
    const scrollH = Math.max(scrollEl.scrollHeight, 1);
    const railH = rail.clientHeight || scrollEl.clientHeight || 1;
    questions.forEach(({ el, index }) => {
      const dot = document.createElement("button");
      dot.type = "button";
      dot.className = "crq-nav-dot";
      dot.dataset.turn = String(index);
      dot.setAttribute("aria-label", "跳转到问题 " + (index + 1));
      dot.style.top = (el.offsetTop / scrollH) * railH + "px";
      dot.onclick = () => jumpToTurn(scrollEl, index);
      if (window.matchMedia("(min-width: 641px)").matches) {
        dot.onmouseenter = () => {
          if (previewHideTimer) {
            clearTimeout(previewHideTimer);
            previewHideTimer = null;
          }
          showPreview(scrollEl, questions, index, dot.getBoundingClientRect());
        };
        dot.onmouseleave = hidePreview;
      }
      rail.appendChild(dot);
    });
  }

  function jumpToTurn(scrollEl, index) {
    const target = scrollEl?.querySelector("#crq-turn-" + index);
    if (!target) return;
    target.scrollIntoView({ behavior: "smooth", block: "start" });
    const rail = scrollEl.closest(".crq-chat-shell")?.querySelector(".crq-chat-nav-rail");
    const dot = rail?.querySelector('.crq-nav-dot[data-turn="' + index + '"]');
    if (dot) {
      dot.classList.add("crq-nav-dot-active");
      setTimeout(() => dot.classList.remove("crq-nav-dot-active"), ACTIVE_MS);
    }
  }

  function render(scrollEl, turns, opts) {
    if (!scrollEl) return;
    scrollEl.innerHTML = "";
    const list = turns || [];
    const extraClass = opts && opts.extraClass;
    if (!list.length && !extraClass) {
      scrollEl.innerHTML = '<div class="crq-chat-hint">输入问题后发送…</div>';
      syncNavRail(scrollEl);
      return;
    }
    let userIdx = 0;
    list.forEach((t) => {
      if (t.role === "user") renderTurn(scrollEl, t, userIdx++);
      else renderTurn(scrollEl, t, userIdx);
    });
    if (extraClass) {
      const d = document.createElement("div");
      d.className = "crq-chat-turn assistant " + extraClass;
      d.textContent = "思考中…";
      scrollEl.appendChild(d);
    }
    syncNavRail(scrollEl);
    if (!(opts && opts.noScroll)) scrollToBottom(scrollEl);
  }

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

  function renderHint(scrollEl, html) {
    if (!scrollEl) return;
    scrollEl.innerHTML = html;
    syncNavRail(scrollEl);
  }

  window.CrqChatUi = {
    ensureShell,
    render,
    renderLive,
    renderHint,
    scrollToBottom,
    syncNavRail,
    jumpToTurn,
  };
})();
