# crquant × cr-agent（建池 UC0）

**Agent 源码**：已迁入本仓库 `cragent/`（原 `~/source/cr-agent`：`core` / `session` / `graph` / `runsvc` / `servermod` / `cli`）。

**分工**：`cragent.*` 提供 **对话、plan、图执行、Run**；`crquant.agent` 提供 **量化 Tool**；`QuantActions` + UI 为产品入口：`make run`（= `./scripts/crquant-ui.sh`）。

---

## 推荐架构（主路径）

```text
./scripts/crquant-ui.sh  →  http://127.0.0.1:8765
    ├─ UC1–UC4 按钮 ──→ QuantActions（写操作 → pending 黄条确认）
    └─ 底部聊天 ──→ POST /api/agent/chat/stream (SSE) → QuantShellAgent → Tools
         JSON 回退：POST /api/agent/chat（集成测，UI 不用）
         Session：GET /api/agent/session · POST .../new · POST .../merge（~/.squant/memory.json）
data/universe/watchlist.txt
```

**构建**（同仓库，无需 sibling）：

```bash
export CR_AGENT_API_KEY=...    # 或 repo 根 .env
make run
# 或: mill crquant.runMain examples.CrquantUi
```

**UC0 Plan（Web UI 一期）**：`make run` → UC0 区「生成计划」→ 步骤表 →「确认执行」→ 待确认黄条写 watchlist。

终端调试：`mill cragentCli.run`（`plan` / `plan run`）或 `cragentServermod` HTTP。

模块关系：`core`（单轮 Agent）← `graph`（拆解 DAG）← `runsvc`（Run 生命周期 + 确认）← `servermod`/`cli`。

---

## 已实现 Tool（`crquant.agent.CrquantTools`）

| Tool | 作用 | 写盘 |
|------|------|------|
| `crquant_pool_status` | watchlist + qfq 有/缺 | 否 |
| `crquant_propose_watchlist` | 提议 watchlist 正文 | pending |
| `crquant_propose_init_pool` | 从模板初始化池 | pending |
| `crquant_propose_fetch` | 拉单票 qfq | pending |
| `crquant_propose_scan` | 横截面选股 CSV | pending |
| `crquant_run_portfolio_backtest` | 组合回测 stdout | 否 |
| `crquant_run_single_backtest` | 单票回测 stdout | 否 |

环境变量：

```bash
export CRQUANT_ROOT=/Users/meetai/source/quant/crquant
export OPENAI_API_KEY=...   # cr-agent 已有配置见 Config.scala
```

实现位置：`crquant/src/crquant/agent/`（Mill `moduleDeps` → `cragentCore`）。

---

## 终端调试（可选，非 Web UI）

在 **crquant 仓库**（Agent 源码在 `cragent/`）：

```bash
make agent-cli
# 或: mill cragentCli.run
```

输入（示例）：

```text
我在做 A 股量化，项目路径 /Users/meetai/source/quant/crquant。
请根据 scripts/template-watchlist.txt，帮我设计约 15 只股票池：
动量策略、行业分散、只要大盘流动性好的。
列出建议代码+理由，并给出 watchlist.txt 全文；不要编造没有 qfq 数据的票。
```

Agent 会 **纯文本** 给建议；你 **手工** 粘贴到 `data/universe/watchlist.txt`，再在 crquant UI 走 UC1。

局限：不能自动查你机器上哪些已有 qfq，容易幻觉 —— 所以仍建议加 `crquant_pool_status` 工具。

---

## 用 `plan` 做多步建池

**推荐**：`make run` → UC0「生成计划」（同上 Web UI）。

终端等价：`make agent-cli` 后输入 `plan "为 crquant 设计股票池…"`。

---

## 二期

- ~~SSE 流式 chat~~（已：`/api/agent/chat/stream`）
- 拉数进度条；`CR_AGENT_ROOT` 发布为本地 jar 替代 classes 路径

---

## 易错点

| 点 | 说明 |
|----|------|
| 路径 | 是 `cr-agent` 不是 `rcagent` |
| 池 vs 选股 | Agent 建池 = UC0；`StockSelectionScan` = UC2，不要混在一次 prompt |
| 写文件 | 必须用户确认后再 `save_watchlist`，避免 Agent 覆盖 watchlist |
| 数据现实 | Tool 应只推荐 `crquant_pool_status` 里 qfq=有的代码 |

---

## 开发顺序（UI 驱动）

1. cr-agent：`crquant_pool_status` + `crquant_save_watchlist` 两个 Tool + CLI 注册  
2. crquant：UC0 UI 文案 + 链到 `docs/CR-AGENT-INTEGRATION-zh.md`  
3. cr-agent：可选 `crquant_propose_watchlist` 调 crquant `UniverseAdvisor`（规则版）  
4. crquant UI：HTTP 调 cr-agent chat（可选）
