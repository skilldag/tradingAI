# Design: Phase 4

## ParallelBacktest
```scala
ParallelBacktest.run(feeds, mkStrategy, cash, commission, parallelism)
// => Map[symbol, BacktestResult]
```

## ParameterOptimizer
- 输入 `ParamGrid(fastPeriods, slowPeriods)`，过滤 `fast < slow`
- `scoreFn: PerformanceStats => Double`，默认夏普
- 并行 `Future` 跑组合，返回按 score 降序

## 策略工厂
`SmaCross.factory(size)(fast, slow) => Strategy` 每次新建实例（无共享状态）

## 易错
- 每个 Future 内独立 `Strategy` 实例
- 使用 `ExecutionContext` 全局池 + `Await` 仅在 demo 边界
