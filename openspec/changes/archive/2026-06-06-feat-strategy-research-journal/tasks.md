# Tasks: feat-strategy-research-journal

## T1: 后台存储
- [x] `research/ResearchRun.scala` · `EquityCurveArtifact.scala` · `ResearchJson.scala`
- [x] `research/ResearchStore.scala` append / list / get / curve / updateNote / delete
- [x] 集成测 `ResearchStoreIntegration`

## T2: backtest 存档
- [x] `PortfolioBacktestResult` + `equityTimes`
- [x] `QuantActions.runPortfolioBacktest` 内进程回测 + `ResearchStore.appendBacktest`
- [x] `UiBackend.runAction(backtest)` 传 agentLink

## T3: HTTP + UI
- [x] `ResearchHandler` + `LocalUiServer` 路由
- [x] `research.html` 列表 · 曲线 · 笔记 PATCH
- [x] `nav.js` 增加「研究」入口

## T4: 文档
- [x] 更新 `openspec/specs/crquant.md` 写盘与 API
- [x] `mill crquant.test` 全绿

## R2 backlog
- [x] scan 存档
- [x] compare API + UI
- [x] Agent 对话跳转（activate session）
- [x] UC2/UC3 lookback 参数

## P1 backlog
- [x] `MomentumFactor` → `FactorExpr.Return`
- [x] UC2 读 StrategySpec factorId（非仅 lookback）
