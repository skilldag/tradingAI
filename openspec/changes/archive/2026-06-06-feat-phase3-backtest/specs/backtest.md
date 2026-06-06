# Spec: backtest

## Broker
- `position: Int` 当前多头股数
- `cash: Double` 可用现金
- `buy(size)` / `sell(size)` 写入 pending，在下一 bar `open` 成交
- 资金不足则忽略买单

## Cerebro.run
- 输入：`TimeSeries`, `Strategy`, `initialCash`, `commissionRate`
- 输出：权益曲线、交易列表、`PerformanceStats`

## PerformanceStats
- 复用 `QuantMetrics` 对日权益收益计算年化、夏普、最大回撤
