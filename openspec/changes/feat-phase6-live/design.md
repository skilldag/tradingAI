# Design: Phase 6

## 事件顺序
```
tick → fillAtTick → onTick → 聚合 bar → onBar → RiskMonitor.check
```

## 与回测差异
| 项 | 回测 | 模拟实盘 |
|----|------|----------|
| 成交 | 下一 bar open | 当前 tick 价 |
| 行情 | 历史 bars | tick 流 |

## WebSocket
`WebSocketFeed` trait + `TODO` 实现；测试仅用 `SimulatedMarketFeed`。
