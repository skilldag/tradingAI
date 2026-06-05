# 示例与策略

## Mill 命令
| 示例 | 命令 |
|------|------|
| HelloQuant | `mill crquant.run` |
| LoadBars | `mill crquant.runMain examples.LoadBars` |
| IndicatorsDemo | `mill crquant.runMain examples.IndicatorsDemo` |
| BacktestDemo | `mill crquant.runMain examples.BacktestDemo` |
| ParallelOptimizeDemo | `mill crquant.runMain examples.ParallelOptimizeDemo` |
| DslDemo | `mill crquant.runMain examples.DslDemo` |
| LivePaperDemo | `mill crquant.runMain examples.LivePaperDemo` |
| BenchmarkDemo | `mill crquant.runMain examples.BenchmarkDemo` |
| MyCsvBacktest | `mill crquant.runMain examples.MyCsvBacktest 600519`（直读 Qlib bin） |
| StockSelectionScan | `mill crquant.runMain examples.StockSelectionScan 5` |

## 内置策略
- `SmaCross(fast, slow, size)` — 双均线多头
- `def_strategy.smaCross(name, fast, slow, size)` — 编译期校验的宏等价

## 自定义策略
```scala
import crquant.backtest.*
import crquant.data.Bar

class MyStrategy extends Strategy:
  override def onBar(index: Int, bar: Bar): Unit =
    if broker.position <= 0 then broker.buy(100)
```

或用 `StrategyDsl.build` + `on(Event.Bar)`（见 Phase 5 文档）。
