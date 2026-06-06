# Proposal: feat-strategy-version-publish

## Why

回测按 `scriptHash` 隐式分组导致 chips 膨胀、版本与实验边界模糊。用户仅需在确认演进节点时固化版本。

## What

- 移除回测自动 `ensureSnapshot` / 隐式 chip
- 深度解读 Tab「发布为新版本」：基于版本、本版说明、实验归因、成功回测
- `version-index.json` 为 chips 唯一数据源
- POST `/versions/publish`；GET `/versions` 改读 index
- 集成测试 `StrategyVersionPublishIntegration`

## Ref

- `docs/superpowers/specs/2026-06-06-strategy-version-publish-design.md`
