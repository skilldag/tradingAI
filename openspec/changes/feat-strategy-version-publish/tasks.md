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

## T5: 文档
- [ ] 更新 `strategy-version-chips-design.md` §4 快照时机
