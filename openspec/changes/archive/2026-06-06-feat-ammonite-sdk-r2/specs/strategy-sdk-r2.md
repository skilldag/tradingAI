# Spec: strategy-sdk R2

## TradeApi（T 登记 → T+1 开盘成交）

| 方法 | 说明 |
|------|------|
| `order(symbol, qty, limitPrice?)` | +qty 买，-qty 卖；limitPrice R2 忽略 |
| `orderTarget(symbol, targetQty)` | 目标股数 |
| `orderTargetPercent(symbol, pct)` | 目标占组合权益比例 |
| `orderTargetValue(symbol, value)` | 目标市值 |
| `rebalanceEqualWeight(symbols)` | R1 等权调仓（并入同一 pending 队列） |

## OrderQueryApi（`ctx.orders`）

| 方法 | 说明 |
|------|------|
| `openOrders` | 未成交委托 |
| `orders` | 全部委托 |
| `trades` | 本 run SdkTrade 列表 |

## 回调

| 生命周期 | 触发 |
|----------|------|
| `handleOrder(ctx, order)` | 下单时 Pending；成交/拒绝时 Filled/Rejected |
| `handleTrade(ctx, trade)` | 开盘成交后 |

## userStore

- 路径：`data/strategies/{id}.user_store.json`
- 回测开始 load → `initialize` 前注入 `ctx.userStore`
- 回测结束 save

## 实现要点

- `PortfolioTradeGateway` 统一 pending 队列
- `PortfolioBroker.executeTarget*` / `executeMarketQty` 复用 T+1、整手、费率
