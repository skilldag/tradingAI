# Proposal: feat-sc-migration

## 为什么

SDK R1–R8 已交付，`.sc` + `crquant.sdk` 为唯一可扩展策略 API。CrQ（`.crq`）自定义 DSL 占代码与文档，且每增 API 需三处改动。应删除 CrQ，统一策略源。

## 做什么

- 删除 CrQ 运行时（Parser/Interpreter/StrategyScriptRunner 等）
- 删除 `resources/strategies/*.crq`；builtin 用 `.sc` 重写
- `StrategySourceStore` 仅读/写 `.sc`
- 归档 `feat-strategy-script`；更新 `openspec/specs/crquant.md`、`roadmap.md`
- 集成测 `ScOnlySourceIntegration`

## 设计参考

- [docs/superpowers/specs/2026-06-06-sc-migration-design.md](../../docs/superpowers/specs/2026-06-06-sc-migration-design.md)

## 非目标

- CrQ → Scala 自动迁移
- `.crq` 编辑 UI
- 删除 Workshop `StrategySpec` / UC2 路径
