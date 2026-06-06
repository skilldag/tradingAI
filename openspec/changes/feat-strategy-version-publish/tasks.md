# Tasks: feat-strategy-version-publish

## T1: StrategyVersionStore + index
- [ ] `version-index.json` 读写与 `publishVersion`
- [ ] `listVersions` / `getVersion` 改以 index 为数据源
- [ ] 移除 `StrategySdkRunner` 回测后 `ensureSnapshot`

## T2: API
- [ ] POST `/api/strategies/{id}/versions/publish`
- [ ] GET `/versions` 返回 `isDraft`、用 `publishedAt`

## T3: 深度解读发布 UI
- [ ] `strategy.html` 发布区 DOM
- [ ] `strategy-insight.js`：基于版本下拉、校验、发布调用
- [ ] `strategy-version.js`：仅已发布 chips + 草稿·当前

## T4: 测试
- [ ] `StrategyVersionPublishIntegration` 单函数集成测试
- [ ] `./mill crquant.test` 通过

## T5: 版本删除（仅已发布版本）
- [ ] `StrategyVersionStore.softDeleteVersion(index)`：设 `deletedAt`，保留 snapshot/md
- [ ] 子版本校验：`parentIndex` 指向待删 index 且未删除 → 拒绝
- [ ] DELETE `/api/strategies/{id}/versions/{index}`
- [ ] GET `/versions` / `getVersion` 过滤 `deletedAt`；已删 hash 返回 404
- [ ] `strategy-version.js`：chip `⋯` / 长按 →「删除版本」+ 确认框（显示 vN 标签）
- [ ] 删除后若当前 URL 为已删版本 → 重定向 `version=current`

## T6: 文档
- [ ] 更新 `strategy-version-chips-design.md` §4 快照时机
