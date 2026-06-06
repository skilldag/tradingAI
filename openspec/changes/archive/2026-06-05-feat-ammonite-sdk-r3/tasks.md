# Tasks: feat-ammonite-sdk-r3

## R3-a: 下单补全
- [x] `trade.orderValue` / `trade.orderPercent` + PendingOrder
- [x] `PortfolioBroker.executeOrderValue` / `executeOrderPercent`
- [x] `orders.order(id)` 单笔查询

## R3-b: 撤单 + 限价
- [x] `trade.cancelOrder`（pending only）
- [x] `limitPrice` 开盘校验，不满足 → Rejected

## R3-c: 调仓周期
- [x] `RebalanceSchedule.weeklyFirst` / `everyNDays(n)`
- [x] `params.rebalance` 解析并驱动 `calendar.isRebalanceDay`

## R3-d: 权重表调仓
- [x] `WeightTable` CSV 加载
- [x] `trade.rebalanceToWeights` + `ctx.weights` 或 `loadWeights`
- [x] 替代 BigQuant `handle_data_weight_based` 文档示例

## R3-e: 因子扩展
- [x] `EngineRegistry` 注册第二因子或 `rankExpr` 接 `ExprEval`
- [x] `SdkRegistry` 更新

## R3-f: 质量
- [x] `ctx.log` 写日志
- [x] `Position.avgCost` 真实成本
- [x] `config.slippage` 暴露
- [x] 集成测 `StrategySdkR3Integration`

## R4  backlog（本 change 不做）

- [ ] 分钟 `BarData.history(freq=Minute)`
- [ ] `handle_tick` / L2
- [ ] `RunMode.Live` / 多账户
