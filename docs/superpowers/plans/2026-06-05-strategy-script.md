# 策略脚本 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans.

**Goal:** CrQ 可编辑策略脚本驱动回测，AI 生成 + UI 保存。

**Architecture:** `.crq` → CrqParser/Validator → CrqInterpreter/PortfolioContext → StrategyScriptRunner → ResearchStore

**Spec:** [docs/superpowers/specs/2026-06-05-strategy-script-design.md](../specs/2026-06-05-strategy-script-design.md)

**OpenSpec:** [openspec/changes/feat-strategy-script](../../openspec/changes/feat-strategy-script)

---

## 已实现（本 session）

| 模块 | 路径 |
|------|------|
| AST/Parser/Validator | `crquant/script/Crq*.scala` |
| 运行时 | `PortfolioContext`, `CrqInterpreter`, `StrategyScriptRunner` |
| 存储 | `StrategySourceStore`, `resources/strategies/*.crq` |
| HTTP | `StrategyBackend.sourceGetJson/Put`, `StrategyHandler` |
| Agent | `ScriptTools`, `PendingKind.SaveStrategyScript` |
| UI | `strategy.html` textarea + 保存 |
| 测试 | `StrategyScriptIntegration` |

## 待办

- 绩效 Tab：`sourceHash` ≠ run.scriptHash 时提示重新回测
- 移除或 alias 旧 `crquant_validate_strategy_spec`
- archive OpenSpec change

**验证:** `mill crquant.test`
