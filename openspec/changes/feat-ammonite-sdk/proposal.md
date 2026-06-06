# Proposal: feat-ammonite-sdk

## 为什么

CrQ 自定义 DSL 每增 API 需改 parser/validator/interpreter，无法承载 BigQuant 级数据/交易能力。用户需要 **真实 Scala** 策略源码 + **Scala idiomatic SDK**。

## 做什么（R1）

- `crquant.sdk.*` 契约：lifecycle、context、calendar、data、account、trade.rebalance、selection.rank
- `StrategySdkRunner` + `ScalaScriptSession`（Scala 3 ScriptEngine 加载 `.sc`）
- `StrategySourceStore` 优先 `.sc`，fallback `.crq`
- 内置 `momentum_top10.sc`；Agent/UI 支持 Scala 脚本
- 集成测 `StrategySdkIntegration`

## 设计参考

- [docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md](../../docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md)

## 非目标（R1）

- `orderTargetPercent` 细粒度下单
- handleOrder/handleTrade 回调
- userStore 持久化
- 删除 CrQ 模块
