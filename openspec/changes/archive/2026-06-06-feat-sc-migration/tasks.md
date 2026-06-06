# Tasks: feat-sc-migration

## T1: 删除 CrQ 运行时
- [x] 删除 `CrqAst` / `CrqParser` / `CrqValidator` / `CrqInterpreter` / `PortfolioContext`
- [x] 删除 `StrategyScriptRunner` / `ScriptApiRegistry`
- [x] 删除 `StrategyScriptIntegration`
- [x] `StrategyRunner` 仅委托 `StrategySdkRunner`

## T2: 策略源 .sc only
- [x] `resources/strategies/momentum_top10.sc` / `momentum_sma.sc`
- [x] 删除 `resources/strategies/*.crq`
- [x] `StrategySourceStore` — 仅读/写 `.sc`
- [x] `ScriptTools` / `StrategyBackend` — `sourceKind: sc` only
- [x] `QuantShellAgent` prompt — 禁止 CrQ / StrategySpec 作为策略产物

## T3: OpenSpec & 文档
- [x] 更新 `openspec/specs/crquant.md`（sdk 包、`.sc` 策略源）
- [x] 更新 `roadmap.md`
- [x] 归档 `feat-strategy-script`

## T4: 测试
- [x] `ScOnlySourceIntegration` — `.sc` only 读写
- [x] `mill crquant.test` 全绿（338）
