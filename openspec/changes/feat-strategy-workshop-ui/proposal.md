# Proposal: 策略工坊 UI

## 为什么

后台 `EngineRegistry` / validate API 已有，但用户无可见入口。需 UC1.5 + Dock「工坊」Tab。

## 做什么

- 流程条插入「策略工坊」
- UC1.5：模板卡片、三块状态、锁定 → 预填 UC2
- Dock 第三 Tab「工坊」+ starter chips
- localStorage 持久化草稿

## 不做什么

- Session 多轮（仍用 `/api/agent/chat` 单轮）
- 自动从 Agent 回复解析 Spec
