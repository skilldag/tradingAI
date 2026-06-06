# Tasks: feat-ammonite-sdk-r4

## R4-a: 分钟 K 线
- [x] `Frequency.Minute`
- [x] `MinuteBarStore` 加载 `data/minute/{symbol}.csv`
- [x] `PortfolioBarData.history(freq=Minute)`
- [x] `PortfolioBacktestLoop` / `StrategySdkRunner` 接线

## R4-b: scriptHash UI
- [x] `StrategyBackend.getJson` 返回 `sourceStale`
- [x] `strategy.html` 警告条 + .sc 文案

## R4-c: 测试
- [x] `StrategySdkR4Integration`

## Backlog（本 change 不做）
- [ ] `handleTick` 生命周期
- [ ] `RunMode.Live`
- [ ] L2 / 多账户
