# Tasks: feat-strategy-version-chips

## T1: StrategyVersionStore
- [x] 快照读写、listVersions、getVersion
- [x] StrategySdkRunner ensureSnapshot
- [x] API `/versions` 与 `/versions/{hashHex}`

## T2: 前端
- [x] `strategy-version.js` 顶栏 chips
- [x] `strategy.html` 全 Tab 联动 + 只读模式

## T3: 测试
- [x] `StrategyVersionChipsIntegration`

## T4: Option A — runs 嵌套于 chips
- [x] `GET /versions` 每版本 `runs` + `draftRuns`
- [x] `strategy-version.js` 顶栏下 run 面板；移除深度解读扁平时间线
