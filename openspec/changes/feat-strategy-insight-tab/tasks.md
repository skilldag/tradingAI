# Tasks: feat-strategy-insight-tab

## T1: StrategyInsightStore
- [x] 新增 `StrategyInsightStore.scala`：brief/version 读写、timeline、context Markdown
- [x] `StrategyBackend` + `StrategyHandler` 四个 insight 端点

## T2: 集成测试
- [x] `StrategyInsightIntegration`：brief/version/timeline/context

## T3: 前端
- [x] `strategy-insight.js`：加载、自动保存、复制、时间线
- [x] `strategy.html` insight panel 改造

## T4: 验证
- [x] `./mill crquant.test` 通过
