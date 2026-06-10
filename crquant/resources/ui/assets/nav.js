(function () {
  const path = location.pathname.replace(/\/$/, "") || "/";
  const isData = path === "/data" || path === "/data.html";
  const isResearch = path === "/research" || path === "/research.html";
  const isStrategies = path === "/strategies" || path === "/strategies.html";
  const isStrategy = path === "/strategy" || path === "/strategy.html";
  const page = isData ? "data" : isResearch ? "research" : isStrategies || isStrategy ? "strategies" : "console";

  const mainItems = [
    { id: "console", href: "/", label: "控制台" },
    { id: "data", href: "/data", label: "数据总览" },
    { id: "strategies", href: "/strategies", label: "策略" },
    { id: "research", href: "/research", label: "研究" },
  ];

  const subItems = [
    { href: "#uc0", label: "建池", target: "uc0" },
    { href: "#uc15", label: "策略工坊", target: "uc15" },
    { href: "#uc1", label: "准备数据", target: "uc1" },
    { href: "#uc2", label: "选股", target: "uc2" },
    { href: "#uc3", label: "组合回测", target: "uc3" },
    { href: "#uc4", label: "单票择时", target: "uc4" },
  ];

  const mainHtml = mainItems
    .map(
      (it) =>
        `<a href="${it.href}" class="app-nav-item${it.id === page ? " active" : ""}" data-page="${it.id}">${it.label}</a>`
    )
    .join("");

  const subHtml =
    page === "console"
      ? subItems
          .map((it) => `<a href="${it.href}" class="app-sub-item" data-target="${it.target}">${it.label}</a>`)
          .join("")
      : "";

  const header = document.createElement("header");
  header.className = "app-header";
  header.innerHTML = `
    <div class="app-nav">
      <a class="app-brand" href="/">crquant</a>
      <nav class="app-menu" aria-label="主导航">${mainHtml}</nav>
      <span class="app-nav-spacer"></span>
      <button type="button" class="app-nav-ai" id="btnGlobalAi" title="AI 对话 (/)">AI</button>
    </div>
    <nav class="app-submenu" aria-label="用例导航">${subHtml}</nav>
  `;

  document.body.classList.add("has-app-nav");
  if (page === "console") document.body.classList.add("has-subnav");
  document.body.insertBefore(header, document.body.firstChild);

  function setActiveSub() {
    if (page !== "console") return;
    const items = header.querySelectorAll(".app-sub-item");
    let current = null;
    const offset = 120;
    subItems.forEach((it) => {
      const el = document.getElementById(it.target);
      if (!el) return;
      if (el.getBoundingClientRect().top <= offset) current = it.target;
    });
    items.forEach((a) => {
      a.classList.toggle("active", a.dataset.target === current);
    });
  }

  header.querySelectorAll(".app-sub-item").forEach((a) => {
    a.addEventListener("click", (e) => {
      const id = a.dataset.target;
      const el = id && document.getElementById(id);
      if (!el) return;
      e.preventDefault();
      el.scrollIntoView({ behavior: "smooth", block: "start" });
      history.replaceState(null, "", "#" + id);
      header.querySelectorAll(".app-sub-item").forEach((x) => x.classList.remove("active"));
      a.classList.add("active");
    });
  });

  if (page === "console") {
    window.addEventListener("scroll", setActiveSub, { passive: true });
    setActiveSub();
    const hash = location.hash.replace("#", "");
    if (hash && document.getElementById(hash)) {
      requestAnimationFrame(() => document.getElementById(hash).scrollIntoView({ block: "start" }));
    }
  }

  const chatUiCss = document.createElement("link");
  chatUiCss.rel = "stylesheet";
  chatUiCss.href = "/assets/agent-chat-ui.css";
  document.head.appendChild(chatUiCss);

  const panelCss = document.createElement("link");
  panelCss.rel = "stylesheet";
  panelCss.href = "/assets/agent-panel.css";
  document.head.appendChild(panelCss);

  function loadAgentPanel() {
    const panelJs = document.createElement("script");
    panelJs.src = "/assets/agent-panel.js";
    panelJs.onload = function () {
      const btn = document.getElementById("btnGlobalAi");
      if (btn) btn.onclick = () => window.CrqAgentPanel && window.CrqAgentPanel.open();
    };
    document.body.appendChild(panelJs);
  }

  const chatUiJs = document.createElement("script");
  chatUiJs.src = "/assets/agent-chat-ui.js";
  chatUiJs.onload = loadAgentPanel;
  document.body.appendChild(chatUiJs);

  document.addEventListener("keydown", (e) => {
    const tag = document.activeElement && document.activeElement.tagName;
    const typing = tag === "INPUT" || tag === "TEXTAREA";
    if (e.key === "/" && !typing && !e.ctrlKey && !e.metaKey) {
      e.preventDefault();
      window.CrqAgentPanel && window.CrqAgentPanel.open();
    }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
      e.preventDefault();
      window.CrqAgentPanel && window.CrqAgentPanel.open();
    }
  });
})();
