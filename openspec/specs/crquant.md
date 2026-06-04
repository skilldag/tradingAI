# crquant 系统规范（当前真值）

## 模块
| 包 | 职责 |
|----|------|
| `crquant.data` | Bar/Tick/TimeSeries/DataLoader |
| `crquant.metrics` | 收益、夏普、回撤 |
| `crquant.indicators` | SMA/EMA/RSI/MACD/布林带/ATR |
| `crquant.backtest` | Broker/Cerebro/Strategy |
| `crquant.optimize` | 并行回测、参数网格 |
| `crquant.dsl` | `def_strategy` 宏 |
| `crquant.live` | tick 行情、LiveEngine、风控 |

## 撮合语义
- **回测**：挂单在下一根 K 线 `open` 成交（`fillAtOpen`）
- **模拟实盘**：挂单在当前 `tick` 价成交（`fillAtTick`）

## 依赖
- Scala 3.8.3, Mill 1.1.2, breeze 2.1.0

## 版本
`io.crquant::crquant:0.1.0`

## 示例入口
见 `docs/examples.md`
