# Proposal: feat-ammonite-sdk-r4

R3 完成后补齐 **分钟行情** 与 **UI 源码一致性提示**；`handle_tick` / 实盘留 R4-b/R5。

## 范围

| 项 | 说明 |
|----|------|
| R4-a | `BarData.history(..., freq=Minute)` + 可选 `data/minute/*.csv` |
| R4-b | 策略页 `sourceHash` vs 默认 run `scriptHash` 不一致警告 |
| 非目标 | `handle_tick` 回调、L2、`RunMode.Live`、多账户 |
