# Proposal: 策略工坊后台

## 为什么

Agent 探讨策略时必须知道**当前代码能跑什么**。纯 LLM 会幻觉未实现的因子；需要代码派生的能力注册表 + Spec 编译器。

## 做什么

- `EngineRegistry`：因子/择时/UC 动作元数据，与 `MomentumFactor`、`SmaCross` 同步
- `StrategyCompiler`：Spec → 三块状态 + UC2/UC3 参数
- Agent tools + `GET/POST /api/workshop/*`
- 集成测（单函数）

## 不做什么（本期）

- 工坊 UI（UC1.5 / Dock Tab）
- Session 多轮
- 动态代码生成 / 聚宽级 IDE
