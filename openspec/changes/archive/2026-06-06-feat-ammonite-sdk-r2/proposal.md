# Proposal: feat-ammonite-sdk-r2

## 为什么

R1 仅支持 `rebalanceEqualWeight`，无法表达单票目标仓位、查询委托/成交，也无法在策略里响应成交回报。

## 做什么

- `TradeApi` 扩展：`order` / `orderTarget` / `orderTargetPercent` / `orderTargetValue`
- `OrderQueryApi`：`openOrders` / `orders` / `trades`
- `StrategyLifecycle`：`handleOrder` / `handleTrade` 回调
- 撮合：仍 **T 日 handleBar 登记 → T+1 开盘** 成交
- `userStore` 持久化到 `data/strategies/{id}.user_store.json`

## 非目标

- 限价单撮合（`limitPrice` 参数保留，R2 按开盘价市价处理）
- 期货 / L2 / 实盘
