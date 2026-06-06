# 策略脚本（CrQ Script）：可编辑源码 + AI 生成

**目标**：策略详情「源码」Tab 展示**可编辑、可执行**的策略程序（JoinQuant 风格）；AI 为主要创作路径，用户确认后可手改；回测由脚本驱动，不再由 `StrategySpec` 硬编码路径执行。

**取代**：[2026-06-05-strategy-catalog-design.md](./2026-06-05-strategy-catalog-design.md) §3「源码 Tab 展示 StrategySpec JSON」；[2026-06-04-strategy-workshop-design.md](./2026-06-04-strategy-workshop-design.md) 中 Agent 以 Spec 为最终产物的设计。

**依赖**：策略目录页、ResearchStore、`PortfolioBroker` / `PortfolioBacktest` 能力、现有 Agent propose 确认流。

---

## 1. 核心决策

| 决策 | 说明 |
|------|------|
| 脚本格式 | `.crq`，JoinQuant 风格 **Python 语法子集**（非真 Scala；Scala 动态编译成本高） |
| 创作路径 | **AI 生成为主** → propose 确认写入 → 源码 Tab 手改为辅 |
| 真相源 | `data/strategies/{id}.crq`；`StrategySpec` 降级为可选只读摘要（从 AST 提取） |
| 执行 | `StrategyScriptRunner`：parse → AST → `PortfolioContext` 事件循环 |
| 安全 | 白名单 API + 禁止 `import`/`exec`/文件 IO；parse 失败不可 run |

---

## 2. 非目标（R1）

- 真 Scala 动态编译（Ammonite / scala-cli）
- BigQuant 可视化 DAG / 模块链
- 用户自建策略 id CRUD（仅编辑内置 id 的用户副本）
- 单票 `Cerebro` 脚本模式（R2）
- 完整 Python 兼容

---

## 3. 架构

```text
UI strategy.html（源码 Tab CodeMirror）
  GET/PUT /api/strategies/{id}/source
        ↓
StrategySourceStore
  resources/strategies/{id}.crq   内置模板（只读 seed）
  data/strategies/{id}.crq        用户副本（可写）
  data/strategies/.meta.json      { id → contentHash, updatedAt }
        ↓
StrategyScriptRunner
  CrqParser → ScriptStrategy AST
  → PortfolioContext（initialize / before_trading / handle_data）
  → PortfolioBroker + 现有因子（MomentumFactor 等）
        ↓
ResearchStore.appendBacktest（strategyId + scriptHash）
```

**与现有模块**

| 模块 | R1 变化 |
|------|---------|
| `StrategyRunner` | 读 `.crq` → `StrategyScriptRunner.run` |
| `StrategyCatalog.sourceText` | 返回 `.crq` 全文（或删除，改 API 字段 `source`） |
| `StrategySpec` / `StrategyCompiler` | 不再驱动回测；Agent 不再输出 Spec 为最终产物 |
| `EngineRegistry` | 演进为 `ScriptApiRegistry`（API + factor id 文档） |
| `PortfolioBacktest` | 逻辑下沉到 `PortfolioContext` 供脚本调用 |

---

## 4. 创作流程（AI 为主）

```text
用户描述意图（工坊 / 策略页）
  → crquant_script_api
  → crquant_read_strategy_script（改稿时）
  → Agent 生成 .crq 全文
  → crquant_validate_strategy_script
  → crquant_propose_strategy_script
  → UI 确认 → 写入 data/strategies/{id}.crq
  → 用户可在源码 Tab PUT 手改
  → POST run → StrategyScriptRunner
```

**Agent 硬规则**

1. 生成前必须 `crquant_script_api`
2. 改稿前必须 `crquant_read_strategy_script`
3. 写入前必须 `crquant_validate_strategy_script` 通过
4. 写入仅 via `crquant_propose_strategy_script`（沿用 pending 确认）
5. validate 失败自修 ≤3 轮；仍失败则向用户说明
6. 禁止声称已回测

---

## 5. CrQ 脚本语言（R1 子集）

**生命周期函数**（均为可选，但 `handle_data` 或等价逻辑必须存在）

```python
def initialize(ctx):
    ctx.pool = "watchlist"
    ctx.top_k = 10
    ctx.lookback = 20
    ctx.rebalance = "monthly_first"

def before_trading(ctx):
    pass

def handle_data(ctx, data):
    if not ctx.is_rebalance_day():
        return
    ranked = ctx.rank("momentum", lookback=ctx.lookback)
    ctx.rebalance_equal_weight(ranked.top(ctx.top_k))
```

**R1 白名单 API**

| API | 说明 |
|-----|------|
| `ctx.pool`, `ctx.top_k`, `ctx.lookback`, `ctx.rebalance` | initialize 中赋值 |
| `ctx.rank(factorId, lookback=...)` | 横截面因子打分 → RankResult |
| `ranked.top(k)` | TopK symbol 列表 |
| `ctx.is_rebalance_day()` | 是否调仓日（由 `ctx.rebalance` 决定） |
| `ctx.rebalance_equal_weight(symbols)` | 次日开盘等权调仓 |
| `data.current(sym, field)` | field: `close`/`open`（R1 可选） |

**R1 注册因子**：`momentum`（与 `EngineRegistry` 同步）

**禁止**：`import`、自定义函数定义、`exec`、文件/网络、Registry 外 API

**Parser**：手写递归下降；语法仅支持 `def`、赋值、调用、`if`/`not`/`return`、字面量。

---

## 6. HTTP API

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/strategies/{id}/source` | 用户副本；无则 seed 内置模板 |
| PUT | `/api/strategies/{id}/source` | body `{ "source": "..." }`；parse 失败仍允许存草稿，返回 errors |
| POST | `/api/strategies/{id}/run` | 必须 parse 成功；body 可选 `{ "pool" }` 覆盖 ctx.pool |
| GET | `/api/strategies/{id}` | 增加 `source`、`sourceHash`；移除或弱化 `spec` 为主展示 |

**GET detail 响应节选**

```json
{
  "ok": true,
  "strategy": { "id": "momentum_top10", "title": "..." },
  "source": "def initialize(ctx):\n  ...",
  "sourceHash": "sha256:...",
  "defaultRunId": "run_abc",
  "defaultPool": "watchlist"
}
```

---

## 7. Agent Tools

| Tool | 作用 |
|------|------|
| `crquant_script_api` | API 签名 + factors + 内置 `.crq` 示例 + forbidden 列表 |
| `crquant_read_strategy_script` | 读 `strategyId` 当前用户脚本 |
| `crquant_validate_strategy_script` | parse + API + pool 数据就绪 |
| `crquant_propose_strategy_script` | pending 提议写入/覆盖 |
| `crquant_list_strategy_templates` | 保留（列内置 id + 摘要） |

**废弃（R1 移除或 alias 到 validate_script）**：`crquant_validate_strategy_spec`、`crquant_engine_capabilities`

**System prompt 第 5 条**改为 Script 工具链；禁止 Spec JSON 作为最终产物。

---

## 8. UI（源码 Tab）

| 现在 | 改后 |
|------|------|
| StrategySpec JSON + 伪代码 | 单一 `.crq` 编辑器（CodeMirror，Python 高亮） |
| 只读 | 保存（PUT）、重置为模板、运行回测 |
| — | 保存/校验错误行号展示 |
| — | 「AI 修改」→ 带当前脚本进工坊对话 |

**脚本变更提示**：`sourceHash` ≠ run 记录的 `scriptHash` 时，绩效 Tab 显示「脚本已更新，请重新回测」。

---

## 9. 存储

```text
crquant/resources/strategies/
  momentum_top10.crq
  momentum_sma.crq

data/strategies/
  momentum_top10.crq      # 用户编辑副本
  .meta.json               # { "momentum_top10": { "hash": "...", "updatedAt": "..." } }
```

**ResearchRun 扩展**：`scriptHash: Option[String]`（run 时脚本内容 hash）

---

## 10. 模块与文件（R1）

```text
crquant/script/
  CrqParser.scala           词法/语法 → AST
  CrqValidator.scala        白名单 API + factor id
  ScriptApiRegistry.scala   文档 JSON（替代 EngineRegistry 对外部分）
  PortfolioContext.scala    ctx API 实现
  StrategyScriptRunner.scala parse + 事件循环 + appendBacktest
  StrategySourceStore.scala  seed / read / write / hash

crquant/workshop/
  StrategyRunner.scala      委托 StrategyScriptRunner
  StrategyCatalog.scala     内置模板路径；去掉伪代码 sourceText

crquant/agent/
  ScriptTools.scala         新 Agent tools
  WorkshopTools.scala       移除 Spec validate（或 thin wrapper）

crquant/ui/
  StrategyBackend.scala     source GET/PUT；detail 含 source
  StrategyHandler.scala     路由 /source

crquant/resources/strategies/*.crq
crquant/resources/ui/strategy.html   CodeMirror + 保存
```

---

## 11. 易错点

| 点 | 说明 |
|----|------|
| 用户写真 Scala | UI 标注「CrQ 脚本」；后缀 `.crq` 非 `.scala` |
| PUT 即 run | run 必须 validate 通过；PUT 允许草稿 |
| Agent 跳过 validate | tool description + system prompt 双约束 |
| Registry 与 factor 漂移 | `momentum` 须在 Parser registry 与 `MomentumFactor` 同步 |
| Spec 与脚本双真相 | R1 只认 `.crq`；Spec 仅可选摘要 |
| 内置模板被用户改坏 | 「重置为模板」从 resources 重新 seed |

---

## 12. 测试

单集成测 `StrategyScriptIntegration`：

1. seed 模板 → GET source 非空
2. PUT 合法脚本 → validate ok → run → trades 含 symbol
3. PUT 非法脚本（未知 API）→ validate errors 含行号
4. propose 流程（可选 mock）写入后 run 成功

运行：`./mill crquant.test` 或项目等价命令。

---

## 13. 分期

| 期 | 交付 |
|----|------|
| **S1** | CrqParser + Validator + PortfolioContext + 内置模板 + GET/PUT source |
| **S2** | StrategyScriptRunner + POST run 接 ResearchStore + scriptHash |
| **S3** | UI 编辑器 + 保存/错误展示 + 脚本变更提示 |
| **S4** | Agent Script tools + prompt + propose 确认 |
| **S5** | 单票 Cerebro 脚本模式；`data.current` 扩展 |
