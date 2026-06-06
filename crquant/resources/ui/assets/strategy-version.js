(function (global) {
  function esc(s) {
    const d = document.createElement("div");
    d.textContent = s || "";
    return d.innerHTML;
  }

  function chipTitle(v) {
    const parts = [];
    if (v.publishedAt) {
      parts.push(new Date(v.publishedAt).toLocaleDateString("zh-CN"));
    }
    if (v.stats && v.stats.sharpeRatio != null) {
      parts.push(`夏普 ${v.stats.sharpeRatio.toFixed(2)}`);
    }
    if (v.versionBriefExcerpt) parts.push(v.versionBriefExcerpt);
    if (v.hashHex && v.hashHex !== "unknown") parts.push(v.hashHex.slice(0, 8) + "…");
    return parts.join(" · ") || v.hashHex;
  }

  function renderRunRows(runs, selectedRunId, onRunClick) {
    if (!runs.length) {
      return '<p class="empty">该版本尚无回测记录</p>';
    }
    return runs
      .map((r) => {
        const active = r.id === selectedRunId ? " version-run-active" : "";
        const st = r.stats || {};
        const kpi = `夏普 ${st.sharpeRatio != null ? st.sharpeRatio.toFixed(2) : "—"}`;
        const note = r.noteExcerpt ? esc(r.noteExcerpt) : '<span class="empty">无归因</span>';
        const dt = r.createdAt ? new Date(r.createdAt).toLocaleDateString("zh-CN") : "";
        return `<button type="button" class="version-run-row${active}" data-run-id="${esc(r.id)}">
          <span class="version-run-meta">${dt} · ${kpi}</span>
          <span class="version-run-note">${note}</span>
        </button>`;
      })
      .join("");
  }

  function init(strategyId, hooks) {
    const chipsEl = document.getElementById("versionChips");
    const runsPanelEl = document.getElementById("versionRunsPanel");
    const runsListEl = document.getElementById("versionRunsList");
    const runsTitleEl = document.getElementById("versionRunsTitle");
    const bannerEl = document.getElementById("versionReadOnlyBanner");
    const bannerLabel = document.getElementById("versionReadOnlyLabel");
    const btnBack = document.getElementById("btnBackCurrent");

    let versions = [];
    let draftRuns = [];
    let isDraft = false;
    let selectedKey = "current";
    let runsExpanded = true;

    function readUrlVersion() {
      const v = new URLSearchParams(location.search).get("version");
      return v && v !== "current" ? v : "current";
    }

    function setUrlVersion(key) {
      const p = new URLSearchParams(location.search);
      if (!key || key === "current") p.delete("version");
      else p.set("version", key);
      const qs = p.toString();
      history.replaceState(null, "", qs ? `?${qs}` : location.pathname);
    }

    function isReadOnly() {
      return selectedKey !== "current";
    }

    function runsForSelected() {
      if (selectedKey === "current") {
        if (draftRuns.length) return draftRuns;
        const cur = versions.find((v) => v.isCurrent);
        return cur ? cur.runs || [] : [];
      }
      const v = versions.find((x) => x.hashHex === selectedKey);
      return v ? v.runs || [] : [];
    }

    function runsPanelTitle() {
      if (selectedKey === "current") {
        if (isDraft) return "草稿·当前 实验";
        const cur = versions.find((v) => v.isCurrent);
        return cur ? `v${cur.index}·当前 实验` : "当前 实验";
      }
      const v = versions.find((x) => x.hashHex === selectedKey);
      return v ? `v${v.index} 实验` : "实验";
    }

    function renderRunsPanel() {
      if (!runsPanelEl || !runsListEl) return;
      const runs = runsForSelected();
      if (runsTitleEl) runsTitleEl.textContent = runsPanelTitle();
      runsPanelEl.style.display = runsExpanded ? "block" : "none";
      runsListEl.innerHTML = renderRunRows(
        runs,
        hooks.getCurrentRunId ? hooks.getCurrentRunId() : null,
        (runId) => {
          if (hooks.onRunSelected) hooks.onRunSelected(runId);
          renderRunsPanel();
        }
      );
      runsListEl.querySelectorAll(".version-run-row").forEach((btn) => {
        btn.onclick = () => {
          if (hooks.onRunSelected) hooks.onRunSelected(btn.dataset.runId);
          renderRunsPanel();
        };
      });
    }

    async function deleteVersion(v) {
      const label = `v${v.index}`;
      const excerpt = v.versionBriefExcerpt ? `\n${v.versionBriefExcerpt}` : "";
      if (!confirm(`确定删除版本 ${label}？${excerpt}\n\n快照与说明文件将保留在磁盘。`)) return;
      const res = await fetch(`/api/strategies/${strategyId}/versions/${v.index}`, {
        method: "DELETE",
      }).then((r) => r.json());
      if (!res.ok) {
        alert(res.error || "删除失败");
        return;
      }
      if (selectedKey === v.hashHex) {
        selectedKey = "current";
        setUrlVersion("current");
      }
      await loadVersions();
      if (selectedKey === "current" && hooks.onSelectCurrent) await hooks.onSelectCurrent();
    }

    function renderChips() {
      if (!chipsEl) return;
      const parts = [];
      versions.forEach((v) => {
        const key = v.isCurrent ? "current" : v.hashHex;
        const active =
          selectedKey === key || (selectedKey === "current" && v.isCurrent && !isDraft);
        const label = `v${v.index}${v.isCurrent && !isDraft ? "·当前" : ""}`;
        parts.push(`<span class="version-chip-wrap">
          <button type="button" class="version-chip${active ? " active" : ""}" data-key="${esc(key)}" title="${esc(chipTitle(v))}">${label}</button>
          <button type="button" class="version-chip-menu" data-index="${v.index}" title="版本操作">⋯</button>
        </span>`);
      });
      if (isDraft) {
        const draftActive = selectedKey === "current";
        parts.push(`<button type="button" class="version-chip draft${draftActive ? " active" : ""}" data-key="current" title="未发布的 live 源码">草稿·当前</button>`);
      } else if (!versions.length) {
        parts.push(`<button type="button" class="version-chip draft active" data-key="current" title="live 源码">当前</button>`);
      }
      chipsEl.innerHTML = parts.join("");
      chipsEl.querySelectorAll(".version-chip").forEach((btn) => {
        btn.onclick = () => selectVersion(btn.dataset.key);
      });
      chipsEl.querySelectorAll(".version-chip-menu").forEach((btn) => {
        btn.onclick = (e) => {
          e.stopPropagation();
          const v = versions.find((x) => x.index === Number(btn.dataset.index));
          if (v) deleteVersion(v);
        };
      });
      renderRunsPanel();
    }

    function updateBanner(detail) {
      if (!bannerEl) return;
      if (!isReadOnly()) {
        bannerEl.style.display = "none";
        return;
      }
      const v = versions.find((x) => x.hashHex === selectedKey);
      const label = v ? `v${v.index}` : selectedKey.slice(0, 8) + "…";
      if (bannerLabel) bannerLabel.textContent = label;
      bannerEl.style.display = "block";
    }

    async function selectVersion(key) {
      selectedKey = key || "current";
      setUrlVersion(selectedKey);
      renderChips();
      await applySelection();
    }

    async function applySelection() {
      if (selectedKey === "current") {
        updateBanner(null);
        await hooks.onSelectCurrent();
        renderRunsPanel();
        return;
      }
      const res = await fetch(`/api/strategies/${strategyId}/versions/${encodeURIComponent(selectedKey)}`).then(
        (r) => r.json()
      );
      if (!res.ok) {
        selectedKey = "current";
        setUrlVersion("current");
        renderChips();
        await hooks.onSelectCurrent();
        return;
      }
      updateBanner(res);
      const v = versions.find((x) => x.hashHex === selectedKey);
      if (v && res.runs) v.runs = res.runs;
      renderRunsPanel();
      await hooks.onSelectVersion(res);
    }

    async function loadVersions() {
      const res = await fetch(`/api/strategies/${strategyId}/versions`).then((r) => r.json());
      if (!res.ok) {
        if (chipsEl) chipsEl.innerHTML = "";
        draftRuns = [];
        renderRunsPanel();
        return;
      }
      versions = res.versions || [];
      draftRuns = res.draftRuns || [];
      isDraft = !!res.isDraft;
      selectedKey = readUrlVersion();
      if (
        selectedKey !== "current" &&
        !versions.some((v) => v.hashHex === selectedKey)
      ) {
        selectedKey = "current";
        setUrlVersion("current");
      }
      renderChips();
      if (selectedKey !== "current") await applySelection();
      else updateBanner(null);
      if (hooks.onVersionsLoaded) hooks.onVersionsLoaded(versions, isDraft);
    }

    if (btnBack) {
      btnBack.onclick = () => selectVersion("current");
    }

    const toggleBtn = document.getElementById("btnToggleVersionRuns");
    if (toggleBtn) {
      toggleBtn.onclick = () => {
        runsExpanded = !runsExpanded;
        toggleBtn.textContent = runsExpanded ? "收起" : "展开";
        renderRunsPanel();
      };
    }

    return {
      loadVersions,
      selectVersion,
      isReadOnly,
      getSelectedKey: () => selectedKey,
      getVersions: () => versions,
      isDraft: () => isDraft,
      refreshRunsPanel: renderRunsPanel,
    };
  }

  global.CrqStrategyVersion = { init };
})(window);
