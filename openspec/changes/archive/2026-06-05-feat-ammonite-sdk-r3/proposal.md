# Proposal: feat-ammonite-sdk-r3

## 为什么

R1/R2 已覆盖组合日频 + 目标仓位下单；与 BigQuant 差距集中在：**按金额/比例下单、撤单、调仓周期、预计算权重表、多因子、日志/限价**。

## 做什么（R3 scope）

| 优先级 | 能力 | BigQuant 参照 |
|--------|------|---------------|
| R3-a | `orderValue` / `orderPercent` | [order_value / order_percent](https://bigquant.com/wiki/doc/omYJxeQM0j) |
| R3-b | `cancelOrder` + pending 撤单 | cancel_order |
| R3-c | `params.rebalance` 生效 | TradingDaysRebalance |
| R3-d | `WeightTable` 权重调仓 | handle_data_weight_based |
| R3-e | `selection.rank` 接 ExprEval / 第二因子 | dai.query 替代路径 |
| R3-f | `ctx.log` 实现 + `Position.avgCost` 真实成本 | logger / get_position |

## 非目标（R4+）

- 分钟/Tick/L2（`handle_tick`）
- 期货/期权/多账户/实盘
- `dai.query` SQL 引擎

## 设计参考

- [docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md](../../docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md)
- BigTrader 结构：[wiki/xpTfEHogFm](https://bigquant.com/wiki/doc/xpTfEHogFm)
- IContext API：[wiki/omYJxeQM0j](https://bigquant.com/wiki/doc/omYJxeQM0j)
