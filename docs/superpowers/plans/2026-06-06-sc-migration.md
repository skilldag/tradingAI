# feat-sc-migration Implementation Plan

> **Status:** ✅ 已完成（2026-06-06）

**Goal:** 删除 CrQ（`.crq`）运行时，策略源统一为 `.sc` + `crquant.sdk`。

**Architecture:** 删除 `CrqParser`/`StrategyScriptRunner` 等；`StrategyRunner` 只走 `StrategySdkRunner`；`StrategySourceStore` 读写 `.sc` only；builtin 模板用 Scala 重写。

**Tech Stack:** Scala 3 · dotty `ScalaScriptSession` · Mill · munit

**设计:** [2026-06-06-sc-migration-design.md](../specs/2026-06-06-sc-migration-design.md)

---

## 已完成任务

| 任务 | 文件 |
|------|------|
| 删 CrQ 运行时 | `CrqAst/Parser/Validator/Interpreter/PortfolioContext/StrategyScriptRunner/ScriptApiRegistry` |
| `.sc` builtin | `resources/strategies/momentum_top10.sc`, `momentum_sma.sc` |
| 删 `.crq` 模板 | `resources/strategies/*.crq` |
| 存储层 | `StrategySourceStore.scala` — `.sc` only |
| 运行路由 | `StrategyRunner.scala` → `StrategySdkRunner` |
| Agent/UI | `ScriptTools.scala`, `StrategyBackend.scala`, `QuantShellAgent` |
| 测试 | `ScOnlySourceIntegration.scala`, `StrategySdkIntegration.scala` |
| 规范 | `openspec/specs/crquant.md`, `roadmap.md` |
| OpenSpec | `feat-sc-migration` archived · `feat-strategy-script` archived |

## 验收

```bash
mill crquant.test   # 338/338
make run            # 策略页编辑/回测 .sc
```

## 易错

- Workshop `StrategySpec` 仍用于 UC2/UC3，与策略脚本无关
