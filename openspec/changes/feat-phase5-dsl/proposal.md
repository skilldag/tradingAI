# Proposal: Phase 5 宏 DSL

## 为什么
降低策略样板代码，用 Scala 3 编译期能力约束参数。

## 范围
- `def_strategy.smaCross`：quotes 生成 `Strategy`
- `StrategyDsl.build` + `on(Event.Bar)` 声明式块
- `fast < slow` 编译期 `compiletime.error`
- 与手写 `SmaCross` 回测结果一致

## 非范围
- 完整 `on(:tick)` 实盘逻辑（仅占位）
