# T.plot Highcharts 对齐（SDK + UI）

**目标**：将 `T.plot` 从 v1「dates+values 写 JSON」升级为 BigQuant 风格 DataFrame → Highcharts options；策略页新增「图表」Tab 用 Highcharts 交互渲染。

**依赖**：`PlotArtifact` v1、`SdkTool`、`StrategyBackend`、R8 M/D/T Facade、`feat-m-derived-join-t-plot`（v1 plot 已交付）。

**非目标**：净值曲线迁 Highcharts；研究页 plot 展示；`options` 函数回调；离线打包 Highcharts；notebook `output='display'`。

---

## 1. 与 BigQuant 差距

| BigQuant | crquant v1 | 本 spec |
|----------|------------|---------|
| `T.plot(df, ...)` DataFrame 输入 | `plot(ctx, title, dates, values)` | **`plot(ctx, df, ...)` 重载** |
| Highcharts/Highstock 交互图 | 无 UI | **Highcharts CDN + 图表 Tab** |
| `candlestick` / `panes` / `options` | 无 | **v1 白名单支持** |
| `output='display'` | 无 notebook | **写盘 + API + UI 拉取** |

---

## 2. 架构（分层 A）

```text
策略脚本 T.plot(ctx, panel, ...)
       ↓ PlotConverter（Scala）
Highcharts options JSON
       ↓ PlotArtifact v2 写盘
data/strategies/plots/{strategyId}/{ts}.json
       ↓ GET /api/strategies/{id}/plots[/{file}]
highcharts-plot.js → Highcharts.stockChart()
```

**不变**：ResearchStore 净值曲线 → `equity-chart.js` canvas（概要/绩效/研究页）。

---

## 3. SDK API

### 3.1 主入口

```scala
def plot(
    ctx: StrategyContext,
    df: PlotInput,
    title: Option[String] = None,
    stock: Option[Boolean] = None,
    chartType: Option[String] = None,
    x: Option[String] = None,
    y: Option[Seq[String]] = None,
    candlestick: Boolean = false,
    panes: Option[Seq[Seq[String]]] = None,
    doublePrecision: Int = 4,
    instrument: Option[String] = None,
    options: Option[io.circe.Json] = None,
): Either[String, Path]
```

### 3.2 PlotInput

| 类型 | 用途 |
|------|------|
| `FeaturePanel` | 研究链；`instrument` 过滤单股时序 |
| `HistoryPanel` | `D.historyData` OHLCV |
| `Map[String, Seq[Double]]` | 简易多 series（key=列名） |
| `io.circe.Json` | 已是 Highcharts config，透传写盘 |

### 3.3 v1 白名单

| 支持 | 不支持 |
|------|--------|
| line / column / area | `options` 回调函数 |
| candlestick（open/high/low/close） | 复杂 panes 百分比（如 `'50%'`） |
| 多 y 列、基本 panes（上下分图） | 横截面热力图 |
| `options` dict 深合并 | `output='display'` |
| `stock` 自动判断（date 索引 → Highstock） | |

### 3.4 兼容

保留 `plot(ctx, title, dates, values, series)` 与 `plotEquity`；内部转简化 converter，输出 v1 或 v2 JSON（前端均支持）。

---

## 4. PlotConverter 要点

```text
FeaturePanel/HistoryPanel
       ↓ instrument 过滤（可选）
按 date 排序 → x 轴（index 或 x 列）
       ↓
选 y 列 / candlestick 四列
       ↓
round(doublePrecision)
       ↓
组装 highcharts.options（series / xAxis / chart.type）
       ↓
深合并用户 options（若提供）
```

**易错**：
- `FeaturePanel` 多 instrument 未指定 `instrument` → `Left("plot: multi-instrument panel, set instrument=...")`
- candlestick 缺 OHLC 列 → `Left`
- `panes` 每 pane 列不存在 → `Left`

---

## 5. 存储 schema v2

**路径**：`data/strategies/plots/{strategyId}/{yyyyMMdd_HHmmss}.json`

```json
{
  "schemaVersion": 2,
  "title": "AAA momentum",
  "strategyId": "momentum_top10",
  "runId": null,
  "createdAt": "2026-06-06T12:00:00Z",
  "highcharts": {
    "chart": { "type": "line" },
    "title": { "text": "AAA momentum" },
    "xAxis": { "categories": ["20240601", "20240602"] },
    "series": [{ "name": "close_0", "data": [1.0, 1.01] }]
  }
}
```

- v1 `{ series: [{ name, dates, values }] }` 保留；UI 读时 v1→v2 适配
- 需 `PortfolioStrategyContext.setDataRoot`；无 dataRoot → `Left`

---

## 6. UI

### 6.1 策略页「图表」Tab

- 列表：`GET /api/strategies/{id}/plots`（按时间倒序）
- 渲染：`GET /api/strategies/{id}/plots/{file}` → `Highcharts.stockChart` 或 `Highcharts.chart`（按 `chart.type` / stock 标志）
- CDN：`highcharts.com/stock/highstock.js`（v1 接受 CDN 依赖）

### 6.2 API 安全

`file` 参数仅 `[a-zA-Z0-9_.-]+\\.json`，拒绝 `..` 路径穿越。

### 6.3 文件

| 文件 | 职责 |
|------|------|
| `ui/StrategyBackend.scala` | `plotsListJson` / `plotGetJson` |
| `ui/StrategyHandler.scala` | 路由 `/plots` |
| `resources/ui/assets/highcharts-plot.js` | 列表 + 渲染 + v1 适配 |
| `resources/ui/strategy.html` | 图表 Tab + script 引用 |

---

## 7. 源码文件

| 文件 | 职责 |
|------|------|
| `sdk/PlotInput.scala` | 输入密封类型 |
| `sdk/PlotConverter.scala` | Panel/Map → Highcharts JSON |
| `sdk/PlotArtifact.scala` | v2 写盘、list、读 |
| `sdk/SdkTool.scala` | `T.plot` 重载 |
| `sdk/SdkRegistry.scala` | API 文档更新 |
| `test/StrategySdkPlotIntegration.scala` | 单文件集成测 |

---

## 8. 测试

`StrategySdkPlotIntegration` 单函数：

1. `FeaturePanel` + `instrument` → JSON `highcharts.series` 非空
2. `HistoryPanel` + `candlestick=true` → series type `candlestick`
3. `plotEquity` 旧 API 仍写盘成功
4. `PlotArtifact.list` 返回条目
5. `SdkRegistry` 含新 plot 签名

手测：策略脚本 `T.plot` → 回测 → 策略页图表 Tab 可见交互图。

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| 分层 | 净值曲线不走 T.plot；勿替换 equity-chart.js |
| 多 instrument | 必须 `instrument=` 或先 `M.filter` |
| schema 兼容 | UI 须同时读 v1/v2 |
| CDN | 离线环境图表 Tab 空白；后续可改本地静态资源 |
| runId | v1 可为 null；研究页关联为 P2 |
