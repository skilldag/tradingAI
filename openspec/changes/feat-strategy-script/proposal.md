# Proposal: feat-strategy-script

## 为什么

策略详情「源码」Tab 当前展示 StrategySpec JSON + 伪代码，不是可执行程序。用户需要 JoinQuant 式可编辑策略代码，且 AI 为主要创作路径。

## 做什么

- 引入 `.crq` 脚本（Python 语法子集）
- `StrategyScriptRunner` 解析并驱动 `PortfolioBacktest` 同等能力
- GET/PUT `/api/strategies/{id}/source`
- UI 源码 Tab 可编辑保存
- Agent Script tools（S4）

## 设计参考

- [docs/superpowers/specs/2026-06-05-strategy-script-design.md](../../docs/superpowers/specs/2026-06-05-strategy-script-design.md)

## 非目标（R1）

- 真 Scala 动态编译
- 单票 Cerebro 脚本
- 用户自建策略 id CRUD
