# T.plot Highcharts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade `T.plot` to accept DataFrame-like inputs, emit Highcharts options JSON, and render interactively on strategy page「图表」Tab.

**Architecture:** Scala `PlotConverter` builds Highcharts `options` → `PlotArtifact` v2 writes JSON → REST API serves files → `highcharts-plot.js` renders via CDN. ResearchStore equity curves stay on canvas.

**Tech Stack:** Scala 3 · circe · JDK HttpServer UI · Highcharts/Highstock CDN · munit

**Spec:** `docs/superpowers/specs/2026-06-06-t-plot-highcharts-design.md`  
**OpenSpec:** `openspec/changes/feat-t-plot-highcharts/`

---

## File map

| File | Action |
|------|--------|
| `sdk/PlotInput.scala` | Create |
| `sdk/PlotConverter.scala` | Create |
| `sdk/PlotArtifact.scala` | Modify — v2 + list |
| `sdk/SdkTool.scala` | Modify — plot overload |
| `sdk/SdkRegistry.scala` | Modify — docs |
| `ui/StrategyBackend.scala` | Modify — plots API |
| `ui/StrategyHandler.scala` | Modify — routes |
| `resources/ui/assets/highcharts-plot.js` | Create |
| `resources/ui/strategy.html` | Modify — Tab |
| `test/StrategySdkPlotIntegration.scala` | Create |

---

### Task 1: PlotInput + PlotConverter core

**Files:**
- Create: `crquant/src/crquant/sdk/PlotInput.scala`
- Create: `crquant/src/crquant/sdk/PlotConverter.scala`

- [ ] **Step 1: PlotInput sealed trait**

```scala
sealed trait PlotInput
object PlotInput:
  final case class PanelFp(data: FeaturePanel) extends PlotInput
  final case class PanelHp(data: HistoryPanel) extends PlotInput
  final case class SeriesMap(cols: Map[String, Seq[Double]]) extends PlotInput
  final case class RawHighcharts(json: io.circe.Json) extends PlotInput
```

- [ ] **Step 2: PlotConverter.toHighcharts**

实现：`FeaturePanel`（单 instrument）、`HistoryPanel`、line series、`doublePrecision` 四舍五入、`stock` 自动判断（date 索引）。

- [ ] **Step 3: candlestick 分支**

`candlestick=true` 时检查 open/high/low/close（HistoryPanel `values` 键或 FeaturePanel feature 名），输出 `series[].type = "candlestick"`。

- [ ] **Step 4: options 深合并**

用户 `options: Option[Json]` 与生成 options 递归合并（series 数组以生成为准，其余 dict merge）。

---

### Task 2: PlotArtifact v2 + SdkTool

**Files:**
- Modify: `crquant/src/crquant/sdk/PlotArtifact.scala`
- Modify: `crquant/src/crquant/sdk/SdkTool.scala`

- [ ] **Step 1: PlotArtifact v2 model**

```scala
final case class PlotArtifactV2(
    title: String,
    strategyId: String,
    runId: Option[String],
    highcharts: io.circe.Json,
    createdAt: String,
    schemaVersion: Int = 2,
)
```

- [ ] **Step 2: writeHighcharts + list**

`list(dataRoot, strategyId): Either[String, Seq[PlotMeta]]` 扫描目录，解析 title/createdAt。

- [ ] **Step 3: SdkTool.plot overload**

```scala
def plot(ctx, df: PlotInput, title: Option[String] = None, ...): Either[String, Path]
```

委托 `PlotConverter` → `PlotArtifact.writeHighcharts`；旧 `plot(ctx, title, dates, values)` 保留。

- [ ] **Step 4: 编译**

```bash
cd /Users/meetai/source/quant/crquant && mill crquant.compile
```

---

### Task 3: 集成测试

**Files:**
- Create: `crquant/test/src/crquant/sdk/StrategySdkPlotIntegration.scala`

- [ ] **Step 1: 写单函数 test**

覆盖：FeaturePanel plot、candlestick HistoryPanel、plotEquity 兼容、PlotArtifact.list、SdkRegistry 含 plot。

- [ ] **Step 2: 运行**

```bash
mill crquant.test -- -z StrategySdkPlotIntegration
```

预期：红 → 绿。

---

### Task 4: UI API

**Files:**
- Modify: `crquant/src/crquant/ui/StrategyBackend.scala`
- Modify: `crquant/src/crquant/ui/StrategyHandler.scala`

- [ ] **Step 1: plotsListJson**

返回 `{ ok, plots: [{ file, title, createdAt, schemaVersion }] }`。

- [ ] **Step 2: plotGetJson**

校验 filename 正则，读 JSON 返回 `{ ok, plot }`。

- [ ] **Step 3: Handler 路由**

```
GET /api/strategies/{id}/plots
GET /api/strategies/{id}/plots/{file}
```

---

### Task 5: 前端图表 Tab

**Files:**
- Create: `crquant/resources/ui/assets/highcharts-plot.js`
- Modify: `crquant/resources/ui/strategy.html`

- [ ] **Step 1: highcharts-plot.js**

- `listPlots(strategyId)` fetch 列表
- `renderPlot(strategyId, file, containerId)` fetch + `Highcharts.stockChart` / `Highcharts.chart`
- v1 适配：`series[{dates,values}]` → 转 options

- [ ] **Step 2: strategy.html**

- 新增 Tab「图表」
- 引入 Highcharts CDN + `highcharts-plot.js`
- `<div id="plotContainer" style="height:400px">` + `<select id="plotSelect">`
- `loadStrategy()` 后加载 plot 列表

- [ ] **Step 3: 手测**

`make run` → 策略含 `T.plot` → 图表 Tab 可见。

---

### Task 6: 文档收尾

**Files:**
- Modify: `crquant/src/crquant/sdk/SdkRegistry.scala`
- Modify: `crquant/src/crquant/sdk/SdkTool.scala` (bigquantMap)
- Modify: `roadmap.md` — T.plot UI 渲染 ✅

- [ ] **Step 1: SdkRegistry 更新 plot 签名**

- [ ] **Step 2: 全量测试**

```bash
mill crquant.test
```

- [ ] **Step 3: OpenSpec tasks 勾选**

`openspec/changes/feat-t-plot-highcharts/tasks.md` 全部 `[x]`。

---

## 验收清单

- [ ] `T.plot(ctx, featurePanel, instrument=Some("AAA"))` 写 v2 JSON
- [ ] `T.plot(ctx, historyPanel, candlestick=true)` series 类型正确
- [ ] 旧 `plotEquity` 不破坏
- [ ] API 列表/读取 plots
- [ ] 策略页图表 Tab Highcharts 交互
- [ ] 绩效 Tab canvas 净值曲线不变
