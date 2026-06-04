# Tasks: feat-phase2-indicators

## T1: OpenSpec 与文档
- [x] 创建 change 目录与 proposal/design/tasks
- [x] 添加 `docs/D-2-phase2-design.md`

## T2: 核心指标实现
- [x] `Indicators.scala`：SMA、EMA、RSI、MACD、布林带、ATR、rollingMaxDrawdown
- [x] `SeriesOps.scala` 链式 API（`Vector` + `TimeSeries.atr`）

## T3: 测试与示例
- [x] `IndicatorsSpec.scala` 集成测试（手工基准）
- [x] `examples/IndicatorsDemo.scala`
- [x] `mill crquant.test` 通过

## T4: 收尾
- [x] 更新 README 阶段进度
- [x] 勾选 tasks 并更新 `.openspec.yaml` status
