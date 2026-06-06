# 显式策略版本发布（深度解读 Tab 发布流）

**目标**：用显式「发布为新版本」取代回测隐式 hash 版本化；仅在用户认为有意义时固化版本。方案 C：发布流并入「深度解读」Tab，不单独开版本管理页。

**依赖**：[2026-06-06-strategy-insight-tab-design.md](./2026-06-06-strategy-insight-tab-design.md)、[2026-06-06-strategy-version-chips-design.md](./2026-06-06-strategy-version-chips-design.md)

---

## 1. 非目标

- 回测成功自动新增 chip / 自动写 snapshot
- 独立「版本管理」页面或 git 式分支合并
- 发布时自动调用外部 Agent
- 目录页 `strategies.html` 展示版本树
- 版本间 diff、回滚到历史版并写回 live 源码
- 深度解读时间线中**实验（run）**的删除（本变更仅支持已发布版本删除）

---

## 2. 版本 vs 实验

| 概念 | 含义 | 存储 | UI |
|------|------|------|-----|
| **实验（run）** | 某次回测执行记录 | `ResearchStore` | 绩效 Tab、深度解读 run 下拉/时间线 |
| **已发布版本** | 用户确认固化的源码快照 + 说明 + 代表 run | `version-index.json` + `snapshots/` + `versions/` | 顶栏 chips |

- 同一 `scriptHash` 可对应多次实验；仅发布时绑定**代表 run**（`representativeRunId`）。
- 改源码后多次回测不产生新版本；演进时间线仍按 hash 分组展示实验，与 chips 解耦。
- 未发布的 live 源码 = **草稿**，不进 `version-index.json`。

---

## 3. 深度解读发布 UI

在现有深度解读面板底部（或工具栏旁）增加发布区：

```text
基于版本    [下拉: 无 / v1 / v2 …]     ← 首版选「无」
本版说明    textarea（必填，写入 versions/{hashHex}.md）
本版实验归因 textarea（必填，绑定当前选中 run，发布时 PATCH note）
[发布为新版本]  （主按钮，需校验通过才可点）
```

**发布前置条件（全部满足）：**

1. 当前选中 run 存在且回测已成功（有 `stats`）
2. 本版说明非空（trim 后）
3. 本版实验归因非空（trim 后）
4. live `.sc` 的 `sourceHash` 尚未出现在 `version-index.json`（同 hash 不可重复发布）

**发布后：**

- 写入 `snapshots/{hashHex}.sc`（当前 live 源码）
- 写入 `versions/{hashHex}.md`（本版说明）
- PATCH 代表 run 的 `note`（若与编辑器内容一致可跳过请求）
- 追加 `version-index.json` 条目（`index`、`parent`、`runId`、`publishedAt`）
- 刷新 chips；若 live hash 已发布，对应 chip 显示 `·当前`

**草稿态**：live hash 不在 index 时，chips 右侧显示 `草稿·当前`（非历史 chip）；`version=current` 仍为 live 可编辑态。

---

## 4. version-index.json schema

路径：`data/strategies/{id}/version-index.json`

```json
{
  "schemaVersion": 1,
  "versions": [
    {
      "index": 1,
      "hashHex": "abc123…",
      "scriptHash": "sha256:abc123…",
      "parentIndex": null,
      "representativeRunId": "run_001",
      "publishedAt": "2026-06-06T10:00:00Z"
    },
    {
      "index": 2,
      "hashHex": "def456…",
      "scriptHash": "sha256:def456…",
      "parentIndex": 1,
      "representativeRunId": "run_003",
      "publishedAt": "2026-06-06T14:30:00Z"
    }
  ]
}
```

| 字段 | 说明 |
|------|------|
| `index` | 从 1 递增，UI 显示 v1、v2… |
| `parentIndex` | 「基于版本」；首版 `null` |
| `representativeRunId` | 发布时选中的 run |
| `publishedAt` | ISO-8601 发布时间 |
| `hashHex` | `scriptHash` 去掉 `sha256:` 前缀 |
| `deletedAt` | 可选；ISO-8601 软删除时间；有值则不出现在 chips / GET `/versions` |

`versions/{hashHex}.md` 仍为版本说明正文；index 不重复存 brief 全文（列表 excerpt 运行时读 md 前 48 字）。软删除**不**从 index 数组移除条目，仅设 `deletedAt`。

---

## 5. API

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/strategies/{id}/versions/publish` | 显式发布 |
| GET | `/api/strategies/{id}/versions` | 从 index 列已发布版本（改实现，非 runs 分组） |
| GET | `/api/strategies/{id}/versions/{hashHex}` | 单版本详情（逻辑保留，数据源改 index + snapshot） |
| DELETE | `/api/strategies/{id}/versions/{index}` | 软删除已发布版本（见 §6） |

### POST `/versions/publish` Body

```json
{
  "parentIndex": null,
  "versionBrief": "加入择时过滤，降低震荡暴露",
  "runId": "run_003",
  "runNote": "夏普 1.1，1 月回撤明显改善"
}
```

`parentIndex`：无父版本传 `null`；否则为已发布版本的 `index`。

### 成功响应

```json
{
  "ok": true,
  "index": 2,
  "hashHex": "def456…",
  "scriptHash": "sha256:def456…",
  "representativeRunId": "run_003",
  "publishedAt": "2026-06-06T14:30:00Z"
}
```

### 失败（示例）

| 条件 | error |
|------|-------|
| 说明/归因为空 | `version brief or run note required` |
| run 不存在/无 stats | `invalid representative run` |
| hash 已发布 | `version already published` |
| parentIndex 无效 | `unknown parent version` |

### GET `/versions` 响应（要点）

- `versions` 仅含 index 中条目，按 `index` 升序
- `firstSeen` 字段改为 `publishedAt`（前端 chip title 用发布时间）
- `isCurrent`：`live sourceHash` 与该项 `scriptHash` 一致
- `stats` / `representativeRunId` 从 index 指向的 run 读取
- 额外字段 `isDraft`（策略级）：live hash 不在 index 时为 `true`
- **不含** `deletedAt` 已设置的条目

### DELETE `/versions/{index}`

路径参数 `{index}` 为 `version-index.json` 中的 `index`（整数，与 chip 标签 v1、v2 对应）。不用 `hashHex`，避免与 parent/child 校验及 UI 标签不一致。

**成功响应**

```json
{ "ok": true, "index": 2, "deletedAt": "2026-06-06T15:00:00Z" }
```

**失败（示例）**

| 条件 | error |
|------|-------|
| index 不存在 | `unknown version` |
| 已软删除 | `version already deleted` |
| 存在子版本（其他条目的 `parentIndex` 指向该 index，且子版本未删除） | `cannot delete version with child versions` |

---

## 6. 版本删除

**Scope**：仅 `version-index.json` / chips 中的**已发布版本**。本变更**不**为深度解读时间线的实验（run）增加删除能力。

**行为**

1. **软删除**：在 index 条目上设置 `deletedAt`（ISO-8601）；chips 与 GET `/versions` 过滤该条目，不再展示。
2. **磁盘保留（R1）**：`snapshots/{hashHex}.sc` 与 `versions/{hashHex}.md` 保留，不 purge；后续迭代可再考虑物理清理。
3. **子版本保护**：若存在**未删除**的已发布版本其 `parentIndex` 等于待删 `index`，拒绝删除并返回 `cannot delete version with child versions`。
4. **最新版可删**：无子版本时，删除当前 index 最大条目允许；chips 刷新后不再显示该 chip。
5. **查看态重定向**：若 URL 为 `version={hashHex}` 且对应版本已软删除，重定向至 `version=current`（live 草稿或带 `·当前` 的已发布版）。
6. **UI**：chip 的 `⋯` 菜单或长按 →「删除版本」；确认框展示版本标签（如 `v2`）及简要说明 excerpt；确认后调用 DELETE API。

**不在本变更**

- 时间线 run 删除
- 硬删除 snapshot / md 文件
- 删除后自动重排 `index` 或修复 `parentIndex` 链

---

## 7. Chips 行为

- **仅展示** `version-index.json` 中的已发布版本（v1、v2…）。
- **`·当前`**：live hash 匹配某已发布项 → 该 chip 后缀 `·当前`；否则顶栏 `草稿·当前`，`version=current` 为 live 草稿。
- 点击历史 chip → 只读查看 snapshot + 代表 run 绩效（与现 chips 设计一致）。
- 无已发布版本时 chips 区为空，仅显示 `草稿·当前`（若有 live 策略）。
- **不展示** `deletedAt` 已设置的条目；chip 菜单中不提供已删版本的入口。

---

## 8. 从当前实现迁移

| 现状 | 目标 |
|------|------|
| `StrategySdkRunner` 回测后 `ensureSnapshot` | **删除**该调用；snapshot 仅在 publish |
| `listVersions` 从 runs `groupBy scriptHash` | 改为读 `version-index.json` |
| 每次回测隐式产生 chip | chips 仅已发布条目 |
| insight 时间线按 hash 分组 | **保留**（实验视角），与 chips 分离 |
| 已有 `snapshots/*.sc`（回测自动写入） | **不**自动写入 index；用户需在深度解读对应该 hash 补发发布，或手动维护 index（无批量迁移脚本） |
| `PUT insight/version` 随时写 md | 保留草稿编辑；**发布**时强制写入并锁定该 hash 进 index |

**兼容**：`GET /versions/{hashHex}` 对 index 外 hash 返回 404；orphan snapshot 文件可保留磁盘但不出现在 chips。

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| index 与 md 双写 | 发布事务：先 snapshot + md，再 append index；index 写失败需可重试且不重复 append |
| hash 重复发布 | 以 `hashHex` 唯一；同源码二次点发布应报错而非静默 |
| parent 成环 | 仅允许选已有 `index`，禁止 `parentIndex >= 新 index` |
| 代表 run 的 scriptHash | 须与发布时 live hash 一致，否则 `invalid representative run` |
| 草稿 vs current URL | `version=current` 始终指 live；历史仅 `version={hashHex}` |
| firstSeen 语义变更 | chips tooltip 用 `publishedAt`，勿再混用 run 最早时间 |
| 内置策略 | 若不允许用户策略以外发布，发布 API 需校验 `UserStrategyStore` |
| 删除 vs 子版本 | 只检查 `parentIndex === 待删 index` 且子条目无 `deletedAt`；已软删子版不阻挡删父版 |
| 删除后 deep link | `GET /versions/{hashHex}` 对已软删 hash 返回 404；前端需同步重定向 |
| index 不复用 | 软删后 `index` 不回收，新 publish 仍递增 max(index)+1 |

---

## 10. 测试

单函数集成测试 `StrategyVersionPublishIntegration`：

1. 创建策略 → 回测成功 → GET `/versions` 断言 **0** 条已发布、`isDraft=true`
2. 不写 snapshot 文件（或断言回测后无新 snapshot 若已移除 runner 逻辑）
3. POST publish（parent=null、brief、runNote、runId）→ 断言 index=1、snapshot、versions md 存在
4. 再次改源码、回测 → GET `/versions` 仍 **1** 条；第二次 publish → index=2、`parentIndex=1`
5. 同 hash 重复 publish → 断言失败
6. GET `/versions/{hashHex}` 代表 run 与 stats 正确
7. DELETE index=2（无子版本）→ GET `/versions` 不含该项；snapshot/md 仍在磁盘
8. 存在 `parentIndex=1` 的 v2 时 DELETE index=1 → 失败 `cannot delete version with child versions`
9. DELETE 后 GET `/versions/{hashHex}` → 404

---

## 11. Option A：实验嵌套于版本 chips（2026-06-06 修订）

**决策**：保留显式发布（多次实验 → 一次发布），但**移除**深度解读 Tab 中独立的「实验记录」时间线；实验（run）改由顶栏版本 chips 下嵌套展示。

### UI

- **删除** `#insightTimelineSection`（深度解读底部扁平 hash 分组时间线）。
- 顶栏 chips 下方增加 `#versionRunsPanel`：选中 chip 后展示该版本下的 run 列表（日期、夏普、归因 excerpt）。
- 点击 run 行 → 同步绩效 Tab `runSelect` 与深度解读 run 下拉，并加载归因。
- 面板可收起/展开；历史只读版本同样展示其 run 列表。

### Run 归属规则

| Chip | runs 来源 |
|------|-----------|
| 已发布 vN | `scriptHash` 与该版本 `scriptHash` 一致的所有 run（含 `representativeRunId`） |
| `vN·当前`（live 已发布） | 同上，来自该已发布版本的 `runs` |
| `草稿·当前` | live `sourceHash` 尚未出现在 `version-index` 时的所有 run → `draftRuns` |

未发布且非当前 live hash 的历史 run 不出现在 chips 面板（仍可在绩效 Tab 全量 run 下拉中访问）。

### API 扩展

`GET /api/strategies/{id}/versions` 每项增加：

```json
"runs": [{ "id": "run_001", "createdAt": "…", "stats": {…}, "noteExcerpt": "…" }]
```

响应级增加 `draftRuns`（`isDraft=true` 时非空）。

`GET /versions/{hashHex}` 同步增加 `runs` 数组（与 `runIds` 一致顺序）。

发布流（POST `/versions/publish`）**不变**。

---

## 12. 改动文件

| 操作 | 路径 |
|------|------|
| 改 | `crquant/src/crquant/script/StrategyVersionStore.scala`（index 读写、publish、soft delete、list 过滤） |
| 改 | `crquant/src/crquant/sdk/StrategySdkRunner.scala`（移除 `ensureSnapshot`） |
| 改 | `crquant/src/crquant/ui/StrategyHandler.scala` / `StrategyBackend.scala`（POST publish、DELETE `/versions/{index}`） |
| 改 | `crquant/resources/ui/assets/strategy-insight.js`（发布区 UI + 校验） |
| 改 | `crquant/resources/ui/assets/strategy-version.js`（草稿态、publishedAt、chip 删除菜单） |
| 改 | `crquant/resources/ui/strategy.html`（发布区 DOM） |
| 测 | `crquant/test/src/crquant/script/StrategyVersionPublishIntegration.scala` |
| 更 | `docs/superpowers/specs/2026-06-06-strategy-version-chips-design.md`（§4 快照时机改为仅发布） |
