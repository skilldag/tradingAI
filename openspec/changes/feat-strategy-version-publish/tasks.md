# Tasks: feat-strategy-version-publish

## T1: StrategyVersionStore + index
- [x] `version-index.json` 读写与 `publishVersion`
- [x] `listVersions` / `getVersion` 改以 index 为数据源
- [x] 移除 `StrategySdkRunner` 回测后 `ensureSnapshot`

## T2: API
- [x] POST `/api/strategies/{id}/versions/publish`
- [x] GET `/versions` 返回 `isDraft`、用 `publishedAt`

## T3: 深度解读发布 UI
- [x] `strategy.html` 发布区 DOM
- [x] `strategy-insight.js`：基于版本下拉、校验、发布调用
- [x] `strategy-version.js`：仅已发布 chips + 草稿·当前

## T4: 测试
- [x] `StrategyVersionPublishIntegration` 单函数集成测试
- [x] `./mill crquant.test` 通过

## T5: 版本删除（仅已发布版本）
- [x] `StrategyVersionStore.softDeleteVersion(index)`：设 `deletedAt`，保留 snapshot/md
- [x] 子版本校验：`parentIndex` 指向待删 index 且未删除 → 拒绝
- [x] DELETE `/api/strategies/{id}/versions/{index}`
- [x] GET `/versions` / `getVersion` 过滤 `deletedAt`；已删 hash 返回 404
- [x] `strategy-version.js`：chip `⋯` / 长按 →「删除版本」+ 确认框（显示 vN 标签）
- [x] 删除后若当前 URL 为已删版本 → 重定向 `version=current`

## T6: 文档
- [x] 更新 `strategy-version-chips-design.md` §4 快照时机

## T7: Option A — 实验嵌套于 chips
- [x] 设计修订：`strategy-version-publish-design.md` §11 Option A
- [x] `StrategyVersionStore`：`VersionRunSummary`、`draftRuns`、每版本 `runs`
- [x] `StrategyBackend.versionsJson` / `versionGetJson` 输出 `runs`、`draftRuns`
- [x] 移除深度解读 `#insightTimelineSection`；`strategy-version.js` 嵌套 run 面板
- [x] 点击 run → 同步绩效 Tab run 选择
