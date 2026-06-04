# Proposal: Phase 2 技术指标库

## 为什么
回测与策略编写需要可复用、已验证的指标函数；阶段 3 `Strategy` 将直接消费 `TimeSeries` 上的指标序列。

## 范围
- 核心：`SMA`, `EMA`, `MACD`, `RSI`, `Bollinger`, `ATR`, `rollingMaxDrawdown`
- 输入：`Vector[Double]` 或 `TimeSeries`（OHLC 用于 ATR）
- 链式：`series.sma(20).ema(5)` 扩展
- 测试：小样本手工基准值（对齐 TA-Lib 惯例，窗口不足为 NaN）

## 非范围
- Parquet、HTTP 数据源
- 回测引擎（阶段 3）
