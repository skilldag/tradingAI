# Design: Phase 2 指标

## 模块
| 文件 | 内容 |
|------|------|
| `indicators/Indicators.scala` | SMA/EMA/RSI/MACD/BB/ATR/滚动回撤 |
| `indicators/SeriesOps.scala` | `Vector[Double]` 链式扩展 |
| `indicators/TimeSeriesOps.scala` | `TimeSeries` 便捷入口 |

## 约定（易错）
- 窗口不足位置填 `Double.NaN`（非 0）
- EMA：首根有效值 = 前 `period` 根 SMA，再递推 `alpha=2/(period+1)`
- RSI：Wilder 平滑（与 TA-Lib 一致）
- MACD：快线12/慢线26/信号9，返回 `(macd, signal, hist)`
- 布林带：中轨 SMA，上下轨 ±k×std（样本 std，n-1）

## 验收
`mill crquant.test` 中 `IndicatorsSpec` 通过与手工基准的断言。
