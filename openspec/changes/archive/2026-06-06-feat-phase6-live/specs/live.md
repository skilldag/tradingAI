# Spec: live

## SimulatedMarketFeed
- 每根 bar 生成 N 个 tick，价格在 [low, high] 线性插值

## LiveEngine.run
- `init` 使用历史 `TimeSeries` 预热指标
- 每个 tick：`fillAtTick` → `onTick` → 若 bar 完成则 `onBar`
- `RiskMonitor` 触发后停止并记录 `halted=true`

## RiskMonitor
- `maxDrawdownPct`：相对权益峰值
- `maxDailyLossPct`：相对当日开盘权益
