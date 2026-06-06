# Proposal: feat-ammonite-sdk-r5

R4 后补齐 **handleTick** 与分钟 tick 回放；实盘 / L2 留后续。

## 范围

| 项 | 说明 |
|----|------|
| R5-a | `StrategyLifecycle.handleTick` + `SdkTick` |
| R5-b | 有 `minuteFeeds` 时按分钟 K 回放 tick |
| R5-c | `BarData.currentTime` 随 tick 推进 |
| 非目标 | tick 即时撮合、`RunMode.Live`、L2 |

## 易错

- tick 内 `trade.*` 仍 **T+1 开盘** 执行（与日线一致）
- 无 minute CSV 时不调用 `handleTick`
