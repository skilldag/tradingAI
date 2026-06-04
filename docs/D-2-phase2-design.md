# Phase 2：技术指标库

## 模块
- `crquant/indicators/Indicators.scala` — 核心计算
- `SeriesOps` — `Vector[Double]` 链式
- `TimeSeriesOps` — `TimeSeries` 入口

## 命令
```bash
mill crquant.runMain examples.IndicatorsDemo
mill crquant.test
```

## 易错点
- 前 `period-1` 根为 **NaN**，策略中需 `!x.isNaN`
- EMA 首值 = 前 period 根 SMA
- RSI/ATR 使用 **Wilder** 平滑

## OpenSpec
`openspec/changes/feat-phase2-indicators/`
