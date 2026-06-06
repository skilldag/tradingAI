# Proposal: feat-ammonite-sdk-r6

R5 tick 回调后，补齐 **tick 即时撮合**（`order` / `orderValue` 在 handleTick 内成交）。

## 范围

- `RunConfig.tickImmediate` — 有 minute 数据时默认开启
- `executePendingAtTick` — 仅 `MarketQty` / `OrderValue`；调仓仍 T+1 开盘
- 非目标：`RunMode.Live`、L2
