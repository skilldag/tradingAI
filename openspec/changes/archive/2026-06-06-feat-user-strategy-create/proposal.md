# Proposal: 用户策略创建与 AI 改稿

## 为什么

策略目录仅有内置模板，用户无法新建自己的策略 id；Agent 改稿也只支持内置 id。

## 做什么

- `/strategies`「+ 创建策略」→ B1 `_starter.sc` 骨架
- `UserStrategyStore` + `POST /api/strategies`
- Agent `propose_create` / 扩展 `propose_script` 支持用户 id
- 策略页 API 参考、跳转控制台对话改稿

## 参考

`docs/superpowers/specs/2026-06-06-user-strategy-create-design.md`
