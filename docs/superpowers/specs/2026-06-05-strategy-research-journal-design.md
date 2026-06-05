# UC2.5 策略研究记录（Research Journal）

**目标**：UC2 scan / UC3 backtest 成功后自动存档；支持参数、指标、净值曲线、笔记、Agent 会话链接；可对比多条 run（如 csi300 动量 lookback 20/60/120）。

**依赖**：[2026-06-04-strategy-workshop-design.md](./2026-06-04-strategy-workshop-design.md)、[2026-06-04-agent-session-design.md](./2026-06-04-agent-session-design.md)

**决策**：本地 JSON 分文件存储；Agent 对话 **只存链接** 不复制 transcript；曲线与元数据分文件。

---

## 1. 非目标

- SQLite / 云同步 / 多用户权限
- 复制完整 Agent transcript 进 research 目录
- 替代 `selection_*.csv` 或 pending 黄条流程
- R1 不做正式「研究项目」CRUD（用 `projectTitle` 字符串分组即可）

---

## 2. 与现有 UC 的关系

```text
工坊 StrategySpec ──预填──► UC2 scan / UC3 backtest
                                │
                                ▼ 成功
                         ResearchStore.append(run)
                                │
                                ▼
                    UC2.5 列表 · 详情 · 对比 · 笔记
```

| 已有 | 研究记录 |
|------|----------|
| `selection_YYYYMMDD.csv` | run 内 `artifacts.selectionCsv` 指向路径 |
| stdout 日志 | run 内 `stats` + 曲线文件 |
| `~/.squant` session | run 内 `agentLink.sessionId` |
| localStorage 工坊草稿 | 可选 `specSnapshot` |

---

## 3. 存储布局

```text
data/
├── universe/                    # 已有
└── research/
    ├── projects.json            # R2：项目索引；R1 可仅含 default 项目
    ├── runs/
    │   └── run_{id}.json        # 元数据 + stats + note + artifact 路径
    └── curves/
        └── run_{id}.json        # 仅净值序列（backtest）
```

**写盘规则**（更新产品定稿：写盘含 `data/research/**`，仍不含 qlib 行情）：

| 操作 | 行为 |
|------|------|
| UC3 backtest 成功 | 先写 `curves/run_{id}.json`，再写 `runs/run_{id}.json` |
| UC2 scan 成功 | 仅写 `runs/run_{id}.json`，`artifacts.selectionCsv` 指向已有 CSV |
| 用户改笔记 | 只更新 `runs/run_{id}.json` 的 `note` |
| 删除 run | 删 run + curve（不删 universe CSV） |

**体量**：~1200 日频点 ≈ 10KB/曲线；100 次实验 ≈ 1MB。R1 用目录扫描列表；run >200 条时加 `research/index.json` 缓存。

---

## 4. 数据模型

### 4.1 `runs/run_{id}.json`

```json
{
  "schemaVersion": 1,
  "id": "run_abc123",
  "createdAt": "2026-06-05T10:30:00Z",
  "kind": "backtest",
  "projectId": "default",
  "projectTitle": "csi300 动量 lookback 对比",
  "params": {
    "pool": "csi300",
    "topK": 5,
    "lookbackDays": 20,
    "factorId": "momentum",
    "asOf": ""
  },
  "specSnapshot": null,
  "stats": {
    "totalReturn": 0.12,
    "annualizedReturn": 0.08,
    "sharpeRatio": 0.85,
    "maxDrawdown": 0.08,
    "tradeCount": 42
  },
  "artifacts": {
    "equityCurve": "curves/run_abc123.json",
    "selectionCsv": null
  },
  "agentLink": {
    "sessionId": "s_xyz",
    "label": "动量 lookback 讨论",
    "summaryExcerpt": "用户想对比 20/60/120 日动量…"
  },
  "note": ""
}
```

`kind`：`scan` | `backtest`。scan 无 `stats` 中部分字段时可省略或 null；无 `equityCurve`。

### 4.2 `curves/run_{id}.json`

```json
{
  "schemaVersion": 1,
  "runId": "run_abc123",
  "dates": ["2020-01-02", "2020-01-03"],
  "values": [100000.0, 100120.5]
}
```

`dates` 与 `PortfolioBacktest` 调仓日/收盘 equity 采样点对齐；UI 画折线只读此文件。

### 4.3 Agent 链接

| 字段 | 说明 |
|------|------|
| `sessionId` | 执行 run 时 active session |
| `label` | session.label 快照 |
| `summaryExcerpt` | 可选，session.summary 前 500 字；session 删除后仍可读 |

完整 turns 仍在 `~/.squant`；UI「打开当时对话」切换 Dock session，不读 research 目录。

---

## 5. 后台模块

| 文件 | 职责 |
|------|------|
| `research/ResearchRun.scala` | case class + JSON 读写 |
| `research/EquityCurveArtifact.scala` | 曲线 JSON |
| `research/ResearchStore.scala` | append / list / get / updateNote / delete |
| `ui/ResearchApiHandler.scala` | HTTP |
| `ui/ResearchJson.scala` | 序列化 |

**改动点**：

| 现有 | 改动 |
|------|------|
| `QuantActions.runScan` / `runImmediate(backtest)` | 成功时调用 `ResearchStore.append` |
| `PortfolioBacktest.run` 或 `StockSelectionBacktest` | 回测路径须拿到 `PortfolioBacktestResult`（含 `equityCurve`），禁止仅 subprocess stdout |
| `AgentSessionHolder` | append 时传入当前 `sessionId` + label/summary |

---

## 6. HTTP API

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/research/runs` | 列表（按 `createdAt` 降序；可选 `projectId`） |
| GET | `/api/research/runs/{id}` | run 元数据 |
| GET | `/api/research/runs/{id}/curve` | 曲线 JSON |
| PATCH | `/api/research/runs/{id}` | body: `{ "note": "..." }` |
| DELETE | `/api/research/runs/{id}` | 删 run + curve |
| POST | `/api/research/compare` | body: `{ "runIds": ["a","b"] }` → stats 并排 + 多曲线 |

---

## 7. UI（UC2.5）

**入口**：顶栏 nav「研究」→ `/research.html`（或 index 内 UC2.5 section）。

**列表**：时间倒序；列：时间、kind、pool、lookback、totalReturn、sharpe、projectTitle。

**详情**：参数表 · 指标卡 · 净值折线（读 curve API）· 笔记 textarea（PATCH 保存）·「打开当时 Agent 对话」。

**对比**：勾选 2–3 run → 叠曲线 + 指标并排（lookback 对比主场景）。

折线组件与 roadmap P2「UC3 净值图」共用，避免两套 chart。

---

## 8. 分期

| 期 | 交付 |
|----|------|
| **R1** | `ResearchStore` + backtest 内进程存档（params/stats/curve）+ 列表 + 单条曲线 + 笔记 PATCH |
| **R2** | scan 存档 + `agentLink` + 「打开对话」+ 多 run 对比 |
| **R3** | `projects.json` 正式项目管理 + 与 StrategySpec 预填联动 |

R1 必须先改 backtest：**UI 内进程调用 `PortfolioBacktest.run`**，否则拿不到 `equityCurve`。

---

## 9. 易错点

| 点 | 说明 |
|----|------|
| subprocess 回测 | `runMill(StockSelectionBacktest)` 只有 stdout，无法存曲线；R1 改为 Scala 直调 |
| lookback 硬编码 | R1 仍可能固定 20；`params.lookbackDays` 须如实写入，待 P1 贯通后再变 |
| 曲线/run 不一致 | 必须先写 curve 再写 run；run 中路径相对 `data/research/` |
| Agent 复制 transcript | 禁止；只 link + excerpt |
| scan 重复存 CSV | 只记 `artifacts.selectionCsv` 路径 |

---

## 10. 测试

单集成测 `ResearchStoreIntegration`：temp `data/research/`，append backtest run，list/get/curve/updateNote，断言 JSON 结构与文件存在。
