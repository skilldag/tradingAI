# Proposal: Phase 3 回测引擎

## 为什么
策略需要可验证的撮合与绩效闭环，阶段 4 参数优化将复用本引擎。

## 范围
- `Broker`：现金、持仓、佣金、下一根 K 线开盘价成交
- `Strategy`：`init` / `onBar`
- `Cerebro`：事件循环
- `Analyzer`：权益曲线、年化收益、夏普、最大回撤
- 示例：`SmaCross` + `BacktestDemo`

## 非范围
- 做空、多品种、参数并行（阶段 4）
