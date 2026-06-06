(function (global) {
  function fmtPct(v) {
    if (v == null || Number.isNaN(v)) return "—";
    return (v * 100).toFixed(2) + "%";
  }

  function esc(s) {
    const d = document.createElement("div");
    d.textContent = s || "";
    return d.innerHTML;
  }

  async function api(path, opts) {
    const r = await fetch(path, opts);
    return r.json();
  }

  function renderStats(container, stats) {
    if (!stats) {
      container.innerHTML = '<p class="empty">暂无绩效数据，请先运行回测</p>';
      return;
    }
    const items = [
      ["累计收益", fmtPct(stats.totalReturn)],
      ["年化", fmtPct(stats.annualizedReturn)],
      ["夏普", stats.sharpeRatio != null ? stats.sharpeRatio.toFixed(4) : "—"],
      ["最大回撤", fmtPct(stats.maxDrawdown)],
      ["交易次数", stats.tradeCount ?? "—"],
    ];
    container.innerHTML = items.map(([l, v]) =>
      `<div class="stat"><div class="label">${l}</div><div>${v}</div></div>`
    ).join("");
  }

  function renderTrades(container, trades) {
    if (!trades?.length) {
      container.innerHTML = '<p class="empty">无成交记录</p>';
      return;
    }
    const rows = trades.slice(0, 50).map((t) =>
      `<tr><td>${esc(t.symbol)}</td><td>${esc(t.side)}</td><td>${t.size}</td><td>${t.price?.toFixed(2)}</td><td>${t.commission?.toFixed(2)}</td></tr>`
    ).join("");
    container.innerHTML = `<table><thead><tr><th>代码</th><th>方向</th><th>数量</th><th>价格</th><th>手续费</th></tr></thead><tbody>${rows}</tbody></table>`;
  }

  async function loadRunPerformance(runId, els) {
    if (!runId) {
      renderStats(els.stats, null);
      if (els.trades) els.trades.innerHTML = '<p class="empty">请先运行回测或 bootstrap 默认 run</p>';
      if (els.chart) {
        const ctx = els.chart.getContext("2d");
        ctx.clearRect(0, 0, els.chart.width, els.chart.height);
      }
      return;
    }
    const runRes = await api(`/api/research/runs/${runId}`);
    if (runRes.ok) {
      renderStats(els.stats, runRes.run.stats);
      if (els.note && runRes.run.note) {
        els.note.textContent = runRes.run.kind === "live_paper"
          ? `纸面 Live · ${runRes.run.note}`
          : runRes.run.note;
        els.note.style.display = "block";
      } else if (els.note) {
        els.note.style.display = "none";
      }
    }
    const curveRes = await api(`/api/research/runs/${runId}/curve`);
    if (curveRes.ok && curveRes.curve && global.CrqEquityChart && els.chart) {
      global.CrqEquityChart.draw(els.chart, curveRes.curve.values, {
        dates: curveRes.curve.dates,
        label: "账户净值",
      });
    }
    if (els.trades) {
      const trRes = await api(`/api/research/runs/${runId}/trades`);
      renderTrades(els.trades, trRes.ok ? trRes.trades : []);
    }
  }

  function initTabs(root) {
    const tabs = root.querySelectorAll(".sd-tab");
    const panels = root.querySelectorAll(".sd-panel");
    tabs.forEach((tab) => {
      tab.onclick = () => {
        tabs.forEach((t) => t.classList.remove("active"));
        panels.forEach((p) => p.classList.remove("active"));
        tab.classList.add("active");
        const id = tab.dataset.tab;
        root.querySelector(`#sd-panel-${id}`)?.classList.add("active");
      };
    });
  }

  global.CrqStrategyDetail = {
    fmtPct,
    esc,
    api,
    renderStats,
    renderTrades,
    loadRunPerformance,
    initTabs,
  };
})(window);
