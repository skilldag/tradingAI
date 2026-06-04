# Phase 6：模拟实盘

## 命令
```bash
mill crquant.runMain examples.LivePaperDemo
mill crquant.test
```

## 模块
| 类型 | 说明 |
|------|------|
| `SimulatedMarketFeed` | K 线 → tick（模拟 WS） |
| `LiveEngine` | tick 驱动 `onTick` / 聚合 `onBar` |
| `Broker.fillAtTick` | 当前 tick 价成交 |
| `RiskMonitor` | 回撤 / 日亏熔断 |
| `WebSocketFeed` | 真实 WS 占位 |

## 易错点
- 回测用 `fillAtOpen`，实盘模拟用 `fillAtTick`
- `history` 用于 `init` 预热指标，与 `feed` 可重叠
- 风控触发后停止消费后续 tick

## OpenSpec
`openspec/changes/feat-phase6-live/`
