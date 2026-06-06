# Design: Phase 3

## 事件顺序（易错）
```
bar i 开盘 → 执行 i-1 日挂单 @ open(i)
         → strategy.onBar(i)
         → 记录收盘权益 @ close(i)
```

## 模块
| 类 | 职责 |
|----|------|
| `Broker` | `buy`/`sell` 挂单，`fillAtOpen` |
| `Strategy` | 策略基类 |
| `BacktestContext` | data + broker + barIndex |
| `Cerebro` | `run` → `BacktestResult` |
| `Analyzer` | 从权益曲线算指标 |

## 撮合
- 仅多头、整股、`size` 股数
- 佣金 = 成交额 × `commissionRate`
