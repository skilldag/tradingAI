# 深度解读 Tab（策略洞察与演进）

**目标**：策略详情「深度解读」Tab 支持一键复制分析上下文（粘贴到外部 DeepSeek）、粘贴保存分析结论，并以 `scriptHash` 为隐式版本轴展示策略演进。

**依赖**：[2026-06-05-strategy-catalog-design.md](./2026-06-05-strategy-catalog-design.md)、[2026-06-05-strategy-research-journal-design.md](./2026-06-05-strategy-research-journal-design.md)

---

## 1. 非目标

- 独立策略版本号（v1/v2）或 git 式 commit 流程
- 回测时自动存源码快照 / 版本 diff（后续增强）
- 内置 Agent 调用 DeepSeek（用户自行在外部粘贴）
- Run 详情页改造（仅策略详情 Tab）

---

## 2. 三层笔记模型

版本 = `scriptHash`（源码 SHA-256 指纹），无需版本表。

| 层级 | 文件/字段 | 回答问题 |
|------|-----------|----------|
| 策略总述 | `data/strategies/{id}/brief.md` | 策略整体逻辑与投资假设 |
| 版本描述 | `data/strategies/{id}/versions/{hashHex}.md` | 该版源码改了什么 |
| 实验归因 | `ResearchRun.note`（已有 PATCH） | 某次回测结果如何解释 |

`hashHex` = `scriptHash` 去掉 `sha256:` 前缀（仅十六进制，文件名安全）。

内置策略 `StrategyCatalogEntry.interpretation`：仅当 `brief.md` 不存在时作为初始展示；用户保存后只读 `brief.md`。

---

## 3. 演进时间线

按 `scriptHash` 分组，组内 run 按 `createdAt` 倒序。

```text
── hash abc… (2026-06-01) ──
   版本描述: 「初版动量 top10，lookback=20」
   ├ run_001  夏普 0.8   归因: 回撤集中在 1 月
   └ run_002  夏普 0.85  归因: 调仓频率 OK

── hash def… (2026-06-05) ──  ← 源码变更点
   版本描述: 「加入择时过滤」
   └ run_003  夏普 1.1   归因: 择时降低震荡暴露
```

当前 `sourceHash` 无对应 `versions/{hashHex}.md` 时，版本描述区显示黄色提示条。

---

## 4. UI（`strategy.html` insight panel）

替换只读 `<pre id="interpretation">`：

```text
工具栏: [复制分析上下文]  Run下拉(与绩效Tab同步)  状态提示

策略总述     textarea, Markdown, 防抖自动保存
当前版本描述 textarea, 绑定 current sourceHash, 防抖自动保存
本次实验归因 textarea, 绑定选中 run, PATCH note

演进时间线   按 scriptHash 分组; 点击 run 行切换 run 并滚动到归因区
```

### 复制分析上下文

一键写入剪贴板，Markdown 分段：

1. 固定提示头（请从逻辑、风险、改进方向分析）
2. 策略身份：id / title / tags / risk / summary
3. 数据池：`defaultPool` + watchlist 标的列表
4. 策略逻辑：完整 `.sc`、spec 可读块、`sourceHash`、`sourceStale` 标注
5. 回测结果（选中 run）：params、stats、成交摘要（前 20 笔）、净值采样（首/中/尾各 5 点）、debug log
6. 已有笔记：brief + 当前 version brief + 该 run note

无 default run 时跳过绩效块并提示先回测；`sourceStale` 时标注绩效基于旧版源码。

---

## 5. API

挂 `StrategyHandler`：

| 方法 | 路径 | Body |
|------|------|------|
| GET | `/api/strategies/{id}/insight` | — |
| PUT | `/api/strategies/{id}/insight/brief` | `{"brief":"..."}` |
| PUT | `/api/strategies/{id}/insight/version` | `{"scriptHash":"sha256:...","brief":"..."}` |
| GET | `/api/strategies/{id}/insight/context?runId=` | — 返回 Markdown 文本 |

Run 归因复用：`PATCH /api/research/runs/{id}`，`{"note":"..."}`。

### GET `/insight` 响应

```json
{
  "ok": true,
  "brief": "",
  "currentScriptHash": "sha256:abc...",
  "versionBrief": "",
  "versionBriefMissing": true,
  "builtinInterpretation": "内置 Markdown…",
  "timeline": [
    {
      "scriptHash": "sha256:abc...",
      "versionBrief": "初版动量",
      "firstSeen": "2026-06-01T10:00:00Z",
      "runs": [
        {
          "id": "run_001",
          "createdAt": "2026-06-01T10:30:00Z",
          "stats": { "totalReturn": 0.12, "sharpeRatio": 0.85, "maxDrawdown": 0.08, "tradeCount": 42 },
          "noteExcerpt": "回撤集中在…"
        }
      ]
    }
  ]
}
```

`noteExcerpt`：note 前 80 字；空则 `""`。

---

## 6. 后端模块

**新增** `StrategyInsightStore`（`crquant/script/`）：

```scala
def briefPath(dataRoot, id): Path
def versionPath(dataRoot, id, scriptHash): Path
def readBrief / writeBrief
def readVersionBrief / writeVersionBrief
def buildTimeline(dataRoot, strategyId): List[TimelineGroup]  // 从 ResearchStore.listByStrategy 聚合
def buildContextMarkdown(root, strategyId, runId): String     // 供 context API
```

**改动**：`StrategyHandler`、`StrategyBackend`；可选从 `getJson` 移除 `interpretation` 直出（改由 insight API 统一）。

---

## 7. 前端模块

**新增** `strategy-insight.js`（或扩 `strategy-detail.js`）：

- `loadInsight(strategyId)` / `saveBrief` / `saveVersionBrief` / `saveRunNote`
- `copyContext(runId)` → GET context 或本地拼 + `navigator.clipboard`
- `renderTimeline(groups)` / 与 `#runSelect` 双向同步
- 自动保存防抖 700ms（与源码 Tab 一致）

---

## 8. 易错点

| 点 | 说明 |
|----|------|
| hash 文件名 | 必须 strip `sha256:`，禁止 `:` 入文件名 |
| 内置 interpretation | 仅作 brief 缺省，不可写回 jar |
| run 无 scriptHash | 旧 run 归入 `"unknown"` 组或按 `null` 单独一组 |
| context 体积 | 成交限 20 笔、曲线采样 15 点，避免剪贴板过大 |
| 绩效 Tab runSelect | insight 与 perf 共用 `#runSelect`，改一处需同步 |

---

## 9. 测试

单函数集成测试 `StrategyInsightIntegration`：

1. 创建用户策略并写入 brief + version brief
2. 模拟 run（或 bootstrap）带 `scriptHash`
3. PATCH run note
4. GET insight 断言 timeline 按 hash 分组、brief 回读正确
5. GET context 断言含源码与 stats 关键字段

---

## 10. 改动文件

| 操作 | 路径 |
|------|------|
| 新增 | `crquant/src/crquant/script/StrategyInsightStore.scala` |
| 改 | `crquant/src/crquant/ui/StrategyHandler.scala` |
| 改 | `crquant/src/crquant/ui/StrategyBackend.scala` |
| 改 | `crquant/resources/ui/strategy.html` |
| 新增 | `crquant/resources/ui/assets/strategy-insight.js` |
| 测 | `crquant/test/src/crquant/script/StrategyInsightIntegration.scala` |
