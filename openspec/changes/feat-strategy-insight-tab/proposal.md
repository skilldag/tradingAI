# Proposal: feat-strategy-insight-tab

## Why

用户需在策略详情「深度解读」Tab 一键复制完整分析上下文到外部 DeepSeek，并将分析结论分层保存，以 `scriptHash` 为轴追踪策略演进。

## What

- `StrategyInsightStore`：brief.md + versions/{hash}.md
- API：insight / brief / version / context
- UI：复制上下文、三层编辑区、演进时间线
- 集成测试 `StrategyInsightIntegration`

## Ref

- `docs/superpowers/specs/2026-06-06-strategy-insight-tab-design.md`
