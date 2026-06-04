# Spec: parallel

## ParallelBacktest.run
- 输入：`Map[String, TimeSeries]`、`mkStrategy: TimeSeries => Strategy`
- 每个品种独立 `Cerebro.run`，`Future` 并行
- 输出：按 symbol 的结果 map

## ParameterOptimizer.gridSearch
- 笛卡尔积 `fast × slow`，`fast < slow`
- 返回 `RankedResult(params, BacktestResult, score)` 列表，按 score 降序
- `best` 取首项

## Timing
- `timed(label)(block)` 返回 `(result, millis)`
