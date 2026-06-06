# Tasks: feat-user-strategy-create

## T1: 存储与骨架
- [x] `_starter.sc` + `UserStrategyStore`
- [x] `StrategySourceStore.knownIds` / write / resetStarter
- [x] `StrategyCatalog.resolve` / `listAll`

## T2: HTTP API
- [x] `POST /api/strategies` + `GET sdk-api` + `POST source/reset`
- [x] `StrategyBackend` 合并用户列表与 resolve

## T3: Agent
- [x] `CreateUserStrategy` pending + `propose_create` tool
- [x] 扩展 read/propose_script + system prompt

## T4: UI
- [x] `strategies.html` 创建弹层
- [x] `strategy.html` API 参考 / AI 对话 / 用户策略
- [x] `index.html` strategyId + dock=chat

## T5: 测试
- [x] `UserStrategyCreateIntegration`
