/** T.plot JSON → Highcharts 渲染（策略页图表 Tab） */
(function (global) {
  const DEFAULT_PLOT_KEY = "__default_equity__";

  function parseYmd(s) {
    if (!s) return null;
    const t = String(s).replace(/-/g, "");
    if (t.length < 8) return null;
    const y = parseInt(t.slice(0, 4), 10);
    const m = parseInt(t.slice(4, 6), 10) - 1;
    const d = parseInt(t.slice(6, 8), 10);
    return Date.UTC(y, m, d);
  }

  function v1ToOptions(plot) {
    const series = (plot.series || []).map((s) => {
      const data = (s.values || []).map((v, i) => {
        const ts = parseYmd(s.dates && s.dates[i]);
        return ts != null ? [ts, v] : v;
      });
      return { name: s.name, type: "line", data };
    });
    return {
      title: { text: plot.title || "plot" },
      xAxis: { type: "datetime" },
      series,
      stock: true,
    };
  }

  function resolveOptions(plot) {
    if (plot.schemaVersion === 2 && plot.highcharts) return plot.highcharts;
    if (plot.series) return v1ToOptions(plot);
    return { title: { text: plot.title || "plot" }, series: [] };
  }

  function render(containerId, plot) {
    const el = document.getElementById(containerId);
    if (!el) return;
    if (!global.Highcharts) {
      el.innerHTML = '<p class="empty">Highcharts 未加载</p>';
      return;
    }
    const opts = resolveOptions(plot);
    const useStock = opts.stock === true || (opts.chart && opts.chart.type === "stock");
    const hasCandle = (opts.series || []).some((s) => s.type === "candlestick");
    const chartOpts = Object.assign({}, opts);
    delete chartOpts.stock;
    if (useStock || hasCandle) {
      if (global.Highcharts.stockChart) global.Highcharts.stockChart(containerId, chartOpts);
      else global.Highcharts.chart(containerId, chartOpts);
    } else {
      global.Highcharts.chart(containerId, chartOpts);
    }
  }

  function curveToPlot(curve) {
    return {
      title: "默认净值曲线（系统）",
      schemaVersion: 1,
      series: [{ name: "equity", dates: curve.dates || [], values: curve.values || [] }],
    };
  }

  async function listPlots(strategyId) {
    const r = await fetch(`/api/strategies/${encodeURIComponent(strategyId)}/plots`);
    const res = await r.json();
    return res.ok ? res.plots || [] : [];
  }

  async function loadPlot(strategyId, file) {
    const r = await fetch(
      `/api/strategies/${encodeURIComponent(strategyId)}/plots/${encodeURIComponent(file)}`
    );
    const res = await r.json();
    if (!res.ok) throw new Error(res.error || "load plot failed");
    return res.plot;
  }

  async function loadDefaultEquity(runId) {
    const r = await fetch(`/api/research/runs/${encodeURIComponent(runId)}/curve`);
    const res = await r.json();
    if (!res.ok || !res.curve) throw new Error(res.error || "no default curve");
    return curveToPlot(res.curve);
  }

  /** defaultRunId 仅 bootstrap 写入；页内回测用最新 run */
  async function resolveFallbackRunId(strategyId, preferredRunId) {
    if (preferredRunId) return preferredRunId;
    const r = await fetch(`/api/strategies/${encodeURIComponent(strategyId)}/runs`);
    const res = await r.json();
    if (!res.ok || !res.runs || !res.runs.length) return null;
    const bt = res.runs.find((x) => x.kind !== "live_paper");
    return (bt || res.runs[0]).id;
  }

  async function init(strategyId, selectId, containerId, metaId, opts = {}) {
    const sel = document.getElementById(selectId);
    const meta = document.getElementById(metaId);
    if (!sel) return;
    const fallbackRunId = await resolveFallbackRunId(
      strategyId,
      opts.defaultRunId || opts.fallbackRunId || null,
    );
    const plots = await listPlots(strategyId);
    sel.innerHTML = "";

    const showPlot = async (file) => {
      try {
        let plot;
        let label;
        if (file === DEFAULT_PLOT_KEY) {
          plot = await loadDefaultEquity(fallbackRunId);
          label = "默认净值曲线（系统）· 非 T.plot";
        } else {
          plot = await loadPlot(strategyId, file);
          label = `${plot.title || file} · schema v${plot.schemaVersion || 1}`;
        }
        render(containerId, plot);
        if (meta) meta.textContent = label;
      } catch (e) {
        if (meta) meta.textContent = String(e.message || e);
        render(containerId, { title: "无数据", series: [] });
      }
    };

    if (plots.length) {
      plots.forEach((p, i) => {
        const o = document.createElement("option");
        o.value = p.file;
        const when = p.createdAt ? new Date(p.createdAt).toLocaleString("zh-CN") : "";
        o.textContent = `${p.title || p.file} · ${when}`;
        sel.appendChild(o);
        if (i === 0) sel.value = p.file;
      });
      sel.onchange = () => showPlot(sel.value);
      await showPlot(sel.value);
      return;
    }

    if (fallbackRunId) {
      const o = document.createElement("option");
      o.value = DEFAULT_PLOT_KEY;
      o.textContent = "默认净值曲线（系统）";
      sel.appendChild(o);
      sel.value = DEFAULT_PLOT_KEY;
      sel.onchange = () => showPlot(sel.value);
      if (meta) {
        meta.textContent = "无 T.plot 自定义图；显示最近回测净值。在脚本中加 T.plot 可画自定义图。";
      }
      await showPlot(DEFAULT_PLOT_KEY);
      return;
    }

    const o = document.createElement("option");
    o.value = "";
    o.textContent = "暂无图表 · 请先运行回测";
    sel.appendChild(o);
    if (meta) meta.textContent = "尚无回测数据。运行回测后显示默认净值；脚本中 T.plot 可添加自定义图。";
    render(containerId, { title: "无数据", series: [] });
  }

  global.CrqHighchartsPlot = {
    init,
    render,
    listPlots,
    loadPlot,
    loadDefaultEquity,
    resolveFallbackRunId,
    v1ToOptions,
    curveToPlot,
  };
})(window);
