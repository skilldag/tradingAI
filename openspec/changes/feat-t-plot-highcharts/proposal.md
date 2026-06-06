# feat-t-plot-highcharts

将 `T.plot` 升级为 BigQuant 风格：策略脚本传入 `FeaturePanel`/`HistoryPanel`，Scala 转为 Highcharts options 写盘；策略页新增「图表」Tab 用 Highcharts 交互渲染。

**设计**：`docs/superpowers/specs/2026-06-06-t-plot-highcharts-design.md`

**分层**：ResearchStore 净值曲线继续 canvas `equity-chart.js`；`T.plot` 仅负责策略自定义调试图。

**v1 范围**：line/column/area、candlestick、基本 panes、`options` dict 深合并；不含 options 回调、研究页展示、净值曲线迁移。
