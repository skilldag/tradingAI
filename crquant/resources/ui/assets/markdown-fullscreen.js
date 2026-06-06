(function (global) {
  const bindings = new Map();
  let overlay = null;
  let activeTextarea = null;
  let mode = "preview";
  let draft = "";

  const els = {};

  function parseMarkdown(text) {
    if (!text || !text.trim()) return '<p class="md-empty">（空）</p>';
    if (typeof marked === "undefined" || typeof DOMPurify === "undefined") {
      return '<p class="md-empty">Markdown 渲染库未加载</p>';
    }
    const raw = marked.parse(text, { gfm: true, breaks: true });
    return DOMPurify.sanitize(raw);
  }

  function getBinding(textarea) {
    return bindings.get(textarea) || { title: "Markdown", readOnly: false };
  }

  function syncToTextarea() {
    if (!activeTextarea) return;
    const prev = activeTextarea.value;
    if (prev === draft) return;
    activeTextarea.value = draft;
    activeTextarea.dispatchEvent(new Event("input", { bubbles: true }));
  }

  function renderPreview() {
    if (els.preview) els.preview.innerHTML = parseMarkdown(draft);
  }

  function setMode(next) {
    if (mode === "edit" && next === "preview") draft = els.editor.value;
    mode = next;
    const readOnly = activeTextarea ? getBinding(activeTextarea).readOnly : false;
    if (els.btnPreview) els.btnPreview.classList.toggle("active", mode === "preview");
    if (els.btnEdit) els.btnEdit.classList.toggle("active", mode === "edit");
    if (els.preview) {
      els.preview.hidden = mode !== "preview";
      if (mode === "preview") renderPreview();
    }
    if (els.editor) {
      els.editor.hidden = mode !== "edit";
      if (mode === "edit") {
        els.editor.value = draft;
        els.editor.readOnly = readOnly;
        els.editor.focus();
      }
    }
  }

  function updateToggleReadOnly() {
    if (!activeTextarea || !els.btnEdit) return;
    const readOnly = getBinding(activeTextarea).readOnly;
    els.btnEdit.disabled = readOnly;
    if (readOnly && mode === "edit") setMode("preview");
  }

  function ensureOverlay() {
    if (overlay) return;
    overlay = document.createElement("div");
    overlay.className = "md-fullscreen-overlay";
    overlay.id = "mdFullscreenOverlay";
    overlay.innerHTML =
      '<div class="md-fullscreen-head">' +
      '  <span class="md-fullscreen-title" id="mdFullscreenTitle"></span>' +
      '  <div class="md-fullscreen-toggle">' +
      '    <button type="button" id="mdBtnPreview" class="active">预览</button>' +
      '    <button type="button" id="mdBtnEdit">编辑</button>' +
      "  </div>" +
      '  <button type="button" class="md-fullscreen-close" id="mdBtnClose">关闭</button>' +
      "</div>" +
      '<div class="md-fullscreen-body">' +
      '  <div class="md-fullscreen-inner">' +
      '    <div class="md-fullscreen-preview" id="mdFullscreenPreview"></div>' +
      '    <textarea class="md-fullscreen-editor" id="mdFullscreenEditor" hidden spellcheck="false"></textarea>' +
      "  </div>" +
      "</div>";
    document.body.appendChild(overlay);

    els.title = overlay.querySelector("#mdFullscreenTitle");
    els.preview = overlay.querySelector("#mdFullscreenPreview");
    els.editor = overlay.querySelector("#mdFullscreenEditor");
    els.btnPreview = overlay.querySelector("#mdBtnPreview");
    els.btnEdit = overlay.querySelector("#mdBtnEdit");
    els.btnClose = overlay.querySelector("#mdBtnClose");

    els.btnPreview.onclick = () => setMode("preview");
    els.btnEdit.onclick = () => {
      if (!els.btnEdit.disabled) setMode("edit");
    };
    els.btnClose.onclick = () => closeAll();

    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && overlay.classList.contains("open")) {
        e.preventDefault();
        closeAll();
      }
    });
  }

  function open(textarea) {
    if (!textarea) return;
    ensureOverlay();
    activeTextarea = textarea;
    const cfg = getBinding(textarea);
    draft = textarea.value || "";
    mode = "preview";
    if (els.title) els.title.textContent = cfg.title || "Markdown";
    updateToggleReadOnly();
    setMode("preview");
    overlay.classList.add("open");
    document.body.classList.add("md-fullscreen-open");
  }

  function closeAll() {
    if (!overlay || !overlay.classList.contains("open")) return;
    if (mode === "edit" && els.editor) draft = els.editor.value;
    syncToTextarea();
    overlay.classList.remove("open");
    document.body.classList.remove("md-fullscreen-open");
    activeTextarea = null;
    mode = "preview";
  }

  function closeIfOpen(textarea) {
    if (activeTextarea === textarea) closeAll();
  }

  function setReadOnly(textarea, readOnly) {
    const cfg = bindings.get(textarea);
    if (!cfg) return;
    cfg.readOnly = !!readOnly;
    if (activeTextarea === textarea) updateToggleReadOnly();
  }

  function bind(textarea, opts) {
    if (!textarea || bindings.has(textarea)) return;
    const cfg = { title: (opts && opts.title) || "Markdown", readOnly: !!(opts && opts.readOnly) };
    bindings.set(textarea, cfg);

    let wrap = textarea.parentElement;
    if (!wrap || !wrap.classList.contains("insight-md-wrap")) {
      wrap = document.createElement("div");
      wrap.className = "insight-md-wrap";
      textarea.parentNode.insertBefore(wrap, textarea);
      wrap.appendChild(textarea);
    }

    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "insight-md-expand";
    btn.title = "全屏预览";
    btn.setAttribute("aria-label", "全屏预览");
    btn.textContent = "⛶";
    btn.onclick = () => open(textarea);
    wrap.appendChild(btn);
  }

  function refreshReadOnly(getReadOnly) {
    bindings.forEach((cfg, textarea) => {
      cfg.readOnly = !!getReadOnly();
      if (activeTextarea === textarea) updateToggleReadOnly();
    });
  }

  global.CrqMarkdownFullscreen = {
    bind,
    setReadOnly,
    closeAll,
    closeIfOpen,
    refreshReadOnly,
  };
})(window);
