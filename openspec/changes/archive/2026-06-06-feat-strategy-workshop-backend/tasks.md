# Tasks: feat-strategy-workshop-backend

## T1: 引擎注册表
- [x] `EngineRegistry` + `StrategySpec` 模型
- [x] `StrategyTemplates` 内置模板

## T2: 编译与校验
- [x] `StrategyCompiler` 三块状态 + UC 参数
- [x] 集成测 `WorkshopEngineIntegration`

## T3: Agent 与 API
- [x] `WorkshopTools` + 注册到 `CrquantTools`
- [x] `GET /api/workshop/capabilities` + `POST /api/workshop/validate`
- [x] 更新 `QuantShellAgent` system prompt
