# Proposal: Phase 4 并行与参数优化

## 为什么
多品种、多参数组合需要并行加速，为策略调参提供工具链。

## 范围
- `ParallelBacktest`：`Future` 并行多 `TimeSeries`
- `ParameterOptimizer`：SMA 网格搜索，按夏普排序
- `Timing`：耗时统计（演示加速）
- 示例 `ParallelOptimizeDemo`

## 非范围
- 分布式集群、遗传算法优化
