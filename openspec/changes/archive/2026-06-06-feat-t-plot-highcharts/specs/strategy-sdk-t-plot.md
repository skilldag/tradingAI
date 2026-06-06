# Strategy SDK — T.plot Highcharts

## T.plot（BigQuant 对齐 v2）

| API | 说明 |
|-----|------|
| `T.plot(ctx, df, title=..., y=..., candlestick=...)` | DataFrame → Highcharts JSON 写盘 |
| `T.plot(ctx, title, dates, values)` | 简写（兼容 v1） |
| `T.plotEquity(ctx, dates, equity)` | 净值序列简写 |

## PlotInput

- `FeaturePanel` — 需 `instrument=` 选单股时序
- `HistoryPanel` — OHLCV；`candlestick=true` 需 open/high/low/close
- `Map[String, Seq[Double]]` — 多 series
- `io.circe.Json` — 透传 Highcharts config

## 存储

- 路径：`data/strategies/plots/{strategyId}/{ts}.json`
- `schemaVersion: 2` 含 `highcharts` 字段；v1 `series[{dates,values}]` 仍可读

## UI

- `GET /api/strategies/{id}/plots` — 列表
- `GET /api/strategies/{id}/plots/{file}` — 完整 JSON
- 策略页「图表」Tab — Highcharts CDN 渲染
- 净值曲线仍走 ResearchStore + canvas（不迁移）

## v1 白名单

- chart：line / column / area / candlestick
- panes：基本上下分图（无百分比 pane）
- `options`：dict 深合并
- 不含：`options` 回调、`output='display'`、研究页 plot Tab

## 测试

- `StrategySdkPlotIntegration` 单文件集成测
