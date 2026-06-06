# Tasks: feat-ammonite-sdk-r2

## R2-1: 类型与 API 契约
- [x] `SdkOrders.scala`（OrderId, SdkOrder, SdkTrade, PendingOrder）
- [x] 扩展 `TradeApi` / `OrderQueryApi` / `StrategyLifecycle`

## R2-2: 撮合与循环
- [x] `PortfolioBroker` 单票下单方法
- [x] `PortfolioTradeGateway` 待执行队列
- [x] `PortfolioBacktestLoop` 开盘执行 + 回调

## R2-3: userStore + 文档
- [x] `UserStoreFile` 读写
- [x] `StrategySdkRunner` 加载/保存
- [x] `SdkRegistry` 更新
- [x] 集成测 `StrategySdkR2Integration`
