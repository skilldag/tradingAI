# Phase 4：并行与参数优化

## API
```scala
ParallelBacktest.run(feeds, SmaCross.forData(100), parallelism = 4)
ParameterOptimizer.gridSearch(data, ParamGrid(...), SmaCross.factory(100))
```

## 命令
```bash
mill crquant.runMain examples.ParallelOptimizeDemo
mill crquant.test
```

## 易错点
- 网格必须 `fast < slow`，否则组合为空
- 每次回测新建 `SmaCross`，勿复用 Strategy 实例
- `Await` 仅用于 demo/批量入口，不在 `onBar` 内阻塞

## OpenSpec
`openspec/changes/feat-phase4-parallel/`
