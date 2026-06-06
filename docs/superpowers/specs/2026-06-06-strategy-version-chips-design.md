# 策略版本 Chips（顶栏切换 + 全 Tab 联动）

**目标**：策略详情页（`/strategy?id=…`）在「← 策略列表」旁显示横向版本 chips；选中某版本后，概要/源码/绩效/图表/深度解读 Tab 统一展示该 `scriptHash` 的快照数据。

**依赖**：[2026-06-06-strategy-insight-tab-design.md](./2026-06-06-strategy-insight-tab-design.md)

---

## 1. 非目标

- 策略目录页（`strategies.html`）改造
- 历史版本源码编辑或「基于 v2 分支」
- 显式 v1/v2 版本号入库（chips 序号仅 UI 展示）
- 版本间 diff 对比

---

## 2. 顶栏布局

```text
[← 策略列表]  │ v1   v2   v3·当前 │  …spacer…  [纸面 Live] [去工坊]
```

| Chip | 内容 |
|------|------|
| 标签 | `v1` `v2` … 按 `firstSeen` 升序 |
| 当前 | 与 live `sourceHash` 一致的项显示 `·当前` |
| title 提示 | 日期、夏普、版本描述首行、hash 前 8 位 |
| 选中 | accent 边框/底色 |
| 溢出 | `overflow-x: auto` 横向滚动 |

**交互：**
- 点击 chip → 设置 `version` 上下文，刷新全部 Tab
- 默认 `version=current`（live 源码 hash）
- 查看历史版本：标题下黄条 `正在查看 v2（只读）· [返回当前]`

**URL：** `?id={strategyId}&version={hashHex}&tab={tab}`  
- `version` 缺省或 `current` → live 版本  
- `hashHex` = `scriptHash` 去掉 `sha256:` 前缀

---

## 3. 各 Tab 联动

| Tab | `current` | 历史 `hashHex` |
|-----|-----------|----------------|
| 概要 | summary + 代表 run KPI + 缩略净值 | 同左，只读 |
| 源码 | 可编辑 live `.sc`；运行/重置可用 | 只读 `snapshots/{hashHex}.sc`；禁用运行/重置/自动保存 |
| 绩效 | 该 hash 的 runs；代表 run 展示曲线/成交 | 同左 |
| 图表 | 代表 run 净值 + `runId` 匹配 T.plot | 同左 |
| 深度解读 | 策略总述 + 该版 version brief + run 归因 | 同左；演进时间线可隐藏（chips 已导航） |

**代表 run：** 该 `scriptHash` 下 `createdAt` 最新的一次回测。

---

## 4. 快照存储

**仅在用户「发布为新版本」时**写入快照（见 [strategy-version-publish-design.md](./2026-06-06-strategy-version-publish-design.md)）。回测不再隐式 `ensureSnapshot`。

```text
data/strategies/{id}/snapshots/{hashHex}.sc   ← publish 时写入
data/strategies/{id}/versions/{hashHex}.md   ← 本版说明
data/strategies/{id}/version-index.json      ← chips 数据源
```

chips 仅展示 `version-index.json` 中已发布条目；无 snapshot 的历史 hash 不应再出现（发布时强制写 snapshot）。

---

## 5. API

| 方法 | 路径 | 响应要点 |
|------|------|----------|
| GET | `/api/strategies/{id}/versions` | 版本列表 |
| GET | `/api/strategies/{id}/versions/{hashHex}` | 单版本：source、versionBrief、representativeRunId、stats |

### GET `/versions` 响应

```json
{
  "ok": true,
  "currentHashHex": "abc...",
  "versions": [
    {
      "index": 1,
      "scriptHash": "sha256:abc...",
      "hashHex": "abc...",
      "firstSeen": "2026-06-01T10:00:00Z",
      "versionBriefExcerpt": "初版动量",
      "representativeRunId": "run_001",
      "stats": { "sharpeRatio": 0.85, "totalReturn": 0.12, "maxDrawdown": 0.08 },
      "hasSnapshot": true,
      "isCurrent": false
    }
  ]
}
```

`index` 从 1 递增（UI 显示 v1、v2…）。

### GET `/versions/{hashHex}` 响应

```json
{
  "ok": true,
  "hashHex": "abc...",
  "scriptHash": "sha256:abc...",
  "source": "// .sc snapshot or live if current",
  "versionBrief": "...",
  "representativeRunId": "run_001",
  "runIds": ["run_001", "run_002"],
  "isCurrent": false,
  "readOnly": true
}
```

---

## 6. 后端模块

**新增** `StrategyVersionStore`（`crquant/script/`）：

```scala
def snapshotPath(dataRoot, id, scriptHash): Path
def ensureSnapshot(dataRoot, id, scriptHash, source): Unit  // 仅首次写入
def readSnapshot(dataRoot, id, scriptHash): Option[String]
def listVersions(dataRoot, strategyId): List[VersionEntry]    // 从 runs 聚合 + snapshot/brief 元数据
def getVersion(dataRoot, strategyId, hashHex): Either[String, VersionDetail]
```

**改动：**
- `StrategySdkRunner`：~~回测后 `ensureSnapshot`~~（已移除，仅 publish 写 snapshot）
- `StrategyHandler` / `StrategyBackend`：versions 端点
- `strategy.html` + 新 `strategy-version.js`：chips 渲染、URL 同步、Tab 只读模式

---

## 7. 前端状态机

```text
selectedVersion = current | hashHex
onChipClick(hashHex) →
  update URL version param
  if hashHex != currentHash → readOnly = true, loadVersionDetail
  else → readOnly = false, loadStrategy (live)
  refresh all visible tab panels
```

源码 Tab `readOnly`：textarea `readOnly` + 隐藏 ▶/重置；显示只读横幅。

---

## 8. 易错点

| 点 | 说明 |
|----|------|
| hashHex vs scriptHash | API 路径用 hashHex；内部 run 存完整 `sha256:` |
| 当前 hash 无 snapshot 文件 | 读 live `.sc`，不强制写 snapshot 直到下次回测 |
| run 无 scriptHash | 归入 `unknown` 组，chip 标签 `v?` 或隐藏 |
| chips 与 insight 时间线 | 实现 chips 后 insight 时间线默认隐藏，避免重复 |
| sourceStale | 仅 `current` 版本显示过期提示 |

---

## 9. 测试

单函数 `StrategyVersionChipsIntegration`：

1. 回测两次（第二次改源码）→ 断言两个 snapshot 文件
2. GET `/versions` 返回 2 项，`isCurrent` 正确
3. GET `/versions/{hashHex}` 含 snapshot 源码与代表 runId

---

## 10. 改动文件

| 操作 | 路径 |
|------|------|
| 新增 | `crquant/src/crquant/script/StrategyVersionStore.scala` |
| 改 | `crquant/src/crquant/sdk/StrategySdkRunner.scala` |
| 改 | `crquant/src/crquant/ui/StrategyHandler.scala` |
| 改 | `crquant/src/crquant/ui/StrategyBackend.scala` |
| 新增 | `crquant/resources/ui/assets/strategy-version.js` |
| 改 | `crquant/resources/ui/strategy.html` |
| 测 | `crquant/test/src/crquant/script/StrategyVersionChipsIntegration.scala` |
