# UC2.5 策略研究记录 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans.

**Goal:** UC3 backtest 成功后自动存档至 `data/research/`；`/research` 页列表、曲线、笔记。

**Architecture:** `ResearchStore` 分文件 JSON；`QuantActions.runPortfolioBacktest` 内进程回测；`ResearchHandler` HTTP；`research.html` 前端。

**Tech Stack:** Scala 3.8.3, circe, JDK HttpServer, canvas 折线

**OpenSpec:** `openspec/changes/feat-strategy-research-journal/`

**Spec:** `docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md`

---

## R1 已完成

| 任务 | 文件 |
|------|------|
| 模型 + Store | `crquant/research/ResearchRun.scala` · `ResearchJson.scala` · `ResearchStore.scala` |
| equityTimes | `PortfolioBacktestResult` · `PortfolioBacktest.scala` |
| 内进程回测 | `QuantActions.runPortfolioBacktest` |
| API | `ResearchBackend.scala` · `ResearchHandler.scala` · `LocalUiServer` |
| UI | `resources/ui/research.html` · `nav.js` |
| 测试 | `test/.../ResearchStoreIntegration.scala` |

## R2 待做

- scan 成功存档 + `selectionCsv` 路径
- POST `/api/research/compare` 多 run 对比 UI
- 「打开当时 Agent 对话」按钮

## 验收

```bash
make run
# UC3 组合回测 → 打开 http://127.0.0.1:8765/research
make test
```
