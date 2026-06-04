# Proposal: Phase 6 实盘接入

## 为什么
回测与实盘需统一策略接口，先以**模拟行情 + 纸面交易**验证 tick 级闭环。

## 范围
- `MarketFeed` / `SimulatedMarketFeed`（由 K 线生成 tick，模拟 WebSocket）
- `Broker.fillAtTick` 即时撮合
- `BarAggregator` + `LiveEngine` 驱动 `onTick` / `onBar`
- `RiskMonitor` 最大回撤、单日亏损熔断
- `AlertSink` 日志告警

## 非范围
- 真实交易所 API、Telegram 推送（接口 TODO）
