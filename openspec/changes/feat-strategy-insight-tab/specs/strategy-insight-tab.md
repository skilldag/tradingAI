# Spec: strategy-insight-tab

## Requirements

- GET `/api/strategies/{id}/insight` 返回 brief、versionBrief、timeline
- PUT brief / version 持久化到 `data/strategies/{id}/`
- GET context 返回分析用 Markdown
- Run 归因复用 PATCH `/api/research/runs/{id}`
- UI 深度解读 Tab 支持复制上下文与三层编辑
