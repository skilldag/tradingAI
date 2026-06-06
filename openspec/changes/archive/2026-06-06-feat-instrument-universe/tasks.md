# Tasks: feat-instrument-universe

## T1: 解析层
- [x] 新增 `data/qlib/InstrumentIndex.scala`（load / membersAt / listNames）
- [x] 新增 `selection/PoolSource.scala`

## T2: Universe / SelectionRunner
- [x] `Universe.load(PoolSource, dataRoot, asOfLocal)` 保留原 watchlist 路径 overload
- [x] `SelectionRunner.run(PoolSource, …)` 替代仅 Path 入口

## T3: Actions / UI / CLI
- [x] `QuantActions.runScan` 支持 payload `pool`
- [x] `UiBackend` scan 读 `pool` 字段
- [x] `index.html` UC2 池下拉
- [x] `StockSelectionScan` 第三参数 `pool`

## T4: 测试与文档
- [x] 集成测试 `InstrumentIndexIntegration`
- [x] 更新 `openspec/specs/crquant.md`
- [x] `mill crquant.test` 全绿
