# Spec: indicators

## SMA(period)
- 输入：长度 n 序列
- 输出：长度 n，`i < period-1` 为 NaN，否则 `[i-period+1..i]` 算术均值

## EMA(period)
- 首有效索引 `period-1`：SMA 初始化
- 之后：`ema[i] = alpha * x[i] + (1-alpha) * ema[i-1]`，`alpha = 2/(period+1)`

## RSI(period)
- Wilder 平滑平均涨跌幅
- 前 `period` 根为 NaN

## MACD
- `macd = EMA12 - EMA26`，`signal = EMA9(macd)`，`hist = macd - signal`

## Bollinger(period, k)
- 中轨 SMA，上下轨 `mid ± k * rollingStd`

## ATR(period)
- TR = max(H-L, |H-prevC|, |L-prevC|)，Wilder 平滑

## rollingMaxDrawdown(period)
- 滚动窗口内峰值回撤比例最大值
