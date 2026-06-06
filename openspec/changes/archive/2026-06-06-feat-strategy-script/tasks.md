# Tasks: feat-strategy-script

## S1: Parser + Store + Templates
- [x] `CrqAst` / `CrqParser` / `CrqValidator`
- [x] `StrategySourceStore` + `resources/strategies/*.crq`
- [x] `ScriptApiRegistry`

## S2: Runtime + HTTP
- [x] `PortfolioContext` / `CrqInterpreter` / `StrategyScriptRunner`
- [x] `StrategyRunner` 委托脚本 runner
- [x] GET/PUT `/api/strategies/{id}/source`
- [x] `ResearchRun.scriptHash`
- [x] 集成测 `StrategyScriptIntegration`

## S3: UI
- [x] `strategy.html` 源码编辑器 + 保存
- [x] 脚本变更提示（scriptHash vs run）

## S4: Agent
- [x] `ScriptTools` + propose/validate/read
- [x] 更新 `QuantShellAgent` prompt
- [ ] 废弃 Spec validate 工具（P2；仍保留 WorkshopTools 兼容）
