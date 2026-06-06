(function (global) {
  const AUTO_SAVE_MS = 700;

  function api(path, opts) {
    return fetch(path, opts).then((r) => r.json());
  }

  function debounce(fn, ms) {
    let t = null;
    return function (...args) {
      if (t) clearTimeout(t);
      t = setTimeout(() => fn.apply(this, args), ms);
    };
  }

  function esc(s) {
    const d = document.createElement("div");
    d.textContent = s || "";
    return d.innerHTML;
  }

  function hashShort(h) {
    if (!h || h === "unknown") return "unknown";
    const hex = h.startsWith("sha256:") ? h.slice(7) : h;
    return hex.slice(0, 8) + "…";
  }

  function syncSelectOptions(fromSel, toSel) {
    if (!fromSel || !toSel) return;
    toSel.innerHTML = fromSel.innerHTML;
    toSel.value = fromSel.value;
  }

  function init(strategyId, hooks) {
    const els = {
      brief: document.getElementById("insightBrief"),
      versionBrief: document.getElementById("insightVersionBrief"),
      runNote: document.getElementById("insightRunNote"),
      versionHash: document.getElementById("insightVersionHash"),
      status: document.getElementById("insightStatus"),
      runSelect: document.getElementById("insightRunSelect"),
      perfRunSelect: document.getElementById("runSelect"),
      copyBtn: document.getElementById("btnCopyInsightContext"),
      publishParent: document.getElementById("publishParentIndex"),
      publishBtn: document.getElementById("btnPublishVersion"),
      publishHint: document.getElementById("publishHint"),
      publishSection: document.getElementById("insightPublishSection"),
    };
    if (!els.brief) return;

    function bindMarkdownFullscreen() {
      if (!global.CrqMarkdownFullscreen) return;
      const readOnly = hooks.isReadOnly && hooks.isReadOnly();
      const fields = [
        { el: els.brief, title: "策略总述" },
        { el: els.runNote, title: "本版实验归因" },
        { el: els.versionBrief, title: "本版说明" },
      ];
      fields.forEach(({ el, title }) => {
        if (el) global.CrqMarkdownFullscreen.bind(el, { title, readOnly });
      });
    }

    function refreshMarkdownReadOnly() {
      if (global.CrqMarkdownFullscreen && hooks.isReadOnly) {
        global.CrqMarkdownFullscreen.refreshReadOnly(hooks.isReadOnly);
      }
    }

    bindMarkdownFullscreen();

    let insight = null;
    let suppressBrief = false;
    let suppressNote = false;
    let currentScriptHash = "";
    let publishedVersions = [];
    let selectedRunStats = null;

    const saveBrief = debounce(async () => {
      if (suppressBrief) return;
      const res = await api(`/api/strategies/${strategyId}/insight/brief`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ brief: els.brief.value }),
      });
      if (els.status) els.status.textContent = res.ok ? "总述已保存" : res.error || "保存失败";
    }, AUTO_SAVE_MS);

    const saveRunNote = debounce(async () => {
      if (suppressNote) return;
      const runId = getSelectedRunId();
      if (!runId) return;
      const res = await api(`/api/research/runs/${runId}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ note: els.runNote.value }),
      });
      if (els.status) els.status.textContent = res.ok ? "归因已保存" : res.error || "保存失败";
      updatePublishState();
    }, AUTO_SAVE_MS);

    function getSelectedRunId() {
      const sel = els.runSelect || els.perfRunSelect;
      return sel && sel.value ? sel.value : hooks.getCurrentRunId();
    }

    function fillParentOptions(versions) {
      if (!els.publishParent) return;
      const cur = els.publishParent.value;
      els.publishParent.innerHTML =
        '<option value="">无（首版）</option>' +
        (versions || [])
          .map((v) => `<option value="${v.index}">v${v.index}</option>`)
          .join("");
      if (cur && versions.some((v) => String(v.index) === cur)) els.publishParent.value = cur;
    }

    function updatePublishState() {
      if (!els.publishBtn) return;
      if (hooks.isReadOnly && hooks.isReadOnly()) {
        els.publishBtn.disabled = true;
        if (els.publishHint) els.publishHint.textContent = "历史版本为只读，请返回当前再发布";
        return;
      }
      const briefOk = (els.versionBrief?.value || "").trim().length > 0;
      const noteOk = (els.runNote?.value || "").trim().length > 0;
      const runId = getSelectedRunId();
      const runOk = !!runId && !!selectedRunStats;
      const hashPublished = publishedVersions.some((v) => v.scriptHash === currentScriptHash);
      const canPublish = briefOk && noteOk && runOk && !hashPublished;
      els.publishBtn.disabled = !canPublish;
      if (els.publishHint) {
        if (hashPublished) els.publishHint.textContent = "当前源码已发布，修改后再发布新版本";
        else if (!runOk) els.publishHint.textContent = "请选择已成功回测的 run";
        else if (!briefOk || !noteOk) els.publishHint.textContent = "请填写本版说明与实验归因";
        else els.publishHint.textContent = "";
      }
    }

    async function loadRunNote(runId) {
      if (!runId || !els.runNote) return;
      if (global.CrqMarkdownFullscreen) global.CrqMarkdownFullscreen.closeIfOpen(els.runNote);
      suppressNote = true;
      const res = await api(`/api/research/runs/${runId}`);
      selectedRunStats = res.ok && res.run ? res.run.stats : null;
      els.runNote.value = res.ok && res.run && res.run.note ? res.run.note : "";
      suppressNote = false;
      updatePublishState();
    }

    async function selectRun(runId) {
      if (!runId) return;
      if (els.perfRunSelect) els.perfRunSelect.value = runId;
      if (els.runSelect) els.runSelect.value = runId;
      hooks.onRunSelected(runId);
      await loadRunNote(runId);
      if (hooks.onRunPanelRefresh) hooks.onRunPanelRefresh();
    }

    async function loadInsight() {
      const res = await api(`/api/strategies/${strategyId}/insight`);
      if (!res.ok) return;
      insight = res;
      currentScriptHash = res.currentScriptHash || "";

      suppressBrief = true;
      els.brief.value = res.brief || "";
      suppressBrief = false;

      if (els.versionBrief && !els.versionBrief.value.trim()) {
        els.versionBrief.value = res.versionBrief || "";
      }

      if (els.versionHash) {
        els.versionHash.textContent = currentScriptHash ? `源码 ${hashShort(currentScriptHash)}` : "";
      }

      const runId = getSelectedRunId();
      await loadRunNote(runId);
      updatePublishState();
    }

    async function publishVersion() {
      if (els.publishBtn.disabled) return;
      const runId = getSelectedRunId();
      const parentVal = els.publishParent?.value;
      const parentIndex = parentVal ? Number(parentVal) : null;
      const body = {
        parentIndex,
        versionBrief: els.versionBrief.value.trim(),
        runId,
        runNote: els.runNote.value.trim(),
      };
      els.publishBtn.disabled = true;
      if (els.publishHint) els.publishHint.textContent = "发布中…";
      const res = await api(`/api/strategies/${strategyId}/versions/publish`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
      });
      if (!res.ok) {
        alert(res.error || "发布失败");
        updatePublishState();
        return;
      }
      if (els.status) els.status.textContent = `已发布 v${res.index}`;
      if (els.versionBrief) els.versionBrief.value = "";
      if (hooks.onPublished) await hooks.onPublished(res);
      updatePublishState();
    }

    function mirrorRunSelect() {
      if (!els.runSelect || !els.perfRunSelect) return;
      syncSelectOptions(els.perfRunSelect, els.runSelect);
      els.runSelect.onchange = () => selectRun(els.runSelect.value);
    }

    function onVersionsLoaded(versions) {
      publishedVersions = versions || [];
      fillParentOptions(publishedVersions);
      updatePublishState();
    }

    els.brief.addEventListener("input", saveBrief);
    if (els.runNote) els.runNote.addEventListener("input", saveRunNote);
    if (els.versionBrief) els.versionBrief.addEventListener("input", updatePublishState);
    if (els.publishParent) els.publishParent.addEventListener("change", updatePublishState);
    if (els.publishBtn) els.publishBtn.onclick = () => publishVersion();

    if (els.copyBtn) {
      els.copyBtn.onclick = async () => {
        const runId = getSelectedRunId();
        const q = runId ? `?runId=${encodeURIComponent(runId)}` : "";
        const res = await api(`/api/strategies/${strategyId}/insight/context${q}`);
        if (!res.ok) {
          alert(res.error || "生成上下文失败");
          return;
        }
        try {
          await navigator.clipboard.writeText(res.context);
          if (els.status) els.status.textContent = "已复制到剪贴板";
        } catch (e) {
          alert("复制失败: " + e.message);
        }
      };
    }

    return {
      loadInsight,
      mirrorRunSelect,
      selectRun,
      onRunsRefreshed: mirrorRunSelect,
      onVersionsLoaded,
      updatePublishState,
      refreshMarkdownReadOnly,
    };
  }

  global.CrqStrategyInsight = { init };
})(window);
