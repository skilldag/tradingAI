# crquant Roadmap

> 最后更新：2026-06-06（+ **Agent 对话 UI（DeepSeek 式）** · `feat-agent-chat-ui` 实现中 · 浮层 Modal + scope 会话已交付）· 仓库：`/Users/meetai/source/quant/crquant`  
> 新 session 入口：[openspec/specs/crquant.md](openspec/specs/crquant.md)

---

## 产品定稿

| 项 | 结论 |
|----|------|
| 入口 | `make run` → http://127.0.0.1:8765/ |
| 导航 | 控制台 · 数据总览 · **策略** · **研究** |
| 数据 | `QLIB_DATA_ROOT` → `DataHub` 直读 bin；**无 CSV 热路径** |
| 股票池 | 默认 `watchlist.txt`；UC2/UC3 可选 `instruments`（csi300 等，调仓日 PIT） |
| 写盘 | `data/universe/**`（pending 确认）+ `data/research/**`（run/curve/trades）+ `data/strategies/user-index.json` + `{id}.sc` + `plots/**`（T.plot） |
| Agent | 全站 **AI 居中浮层**（`/` · ⌘K · 顶栏）+ Dock（控制台）+ SSE + **DeepSeek 式对话**（左右气泡 · 问题导航轨）+ **scope 会话**（`strategy:{id}` / `global` · `~/.squant`） |
| **策略源码** | **`.sc` + `crquant.sdk`**（`D.*` / `M.*` / `T.*` Facade） |

---

## 已交付（Baseline）

```text
qlib_bin → DataHub / FactorExpr / ExprEval
       → SelectionRunner · PortfolioBacktest（PIT universeOn）
       → LocalUiServer UC0–UC4 + /data dashboard

研究 & 策略（2026-06-05）
       → ResearchStore（run / curve / trades / strategyId / scriptHash）
       → /research  实验列表 · 对比 · 笔记 · Agent 链接
       → StrategyCatalog + StrategyRunner
       → /strategies · /strategy?id=…  五 Tab（概要/源码/绩效/**图表**/解读）
       → POST /api/strategies/{id}/run  页内回测
       → GET /api/strategies/{id}/plots  T.plot JSON · Highcharts 渲染

用户策略创建（2026-06-06）
       → `/strategies`「+ 创建策略」· 仅填名称 · id 自动 `s_{epochMillis}`
       → `UserStrategyStore` + `_starter.sc`（B1 入门骨架 · UTF-8）
       → POST /api/strategies · GET sdk-api · POST source/reset
       → Agent `propose_create` / `propose_script`（用户 id）· 源码 Tab「与 AI 对话改稿」

全站 Agent 浮层 · scope 会话（2026-06-06）
       → `agent-panel.js` **居中 Glass Modal** · 全页顶栏 **AI** · `/` / ⌘K
       → 策略改稿 / 研究 **不跳转**控制台；`CrqAgentContext` 自动识别 scope
       → 一策略一会话 `strategy:{id}`；研究选中 Run 同 scope；其余 `global`
       → POST `/api/agent/session/scope` · `/reset` · chat 带 `scopeKey`
       → pending 确认 · `crquant:strategy-updated` 刷新源码
       → 控制台 Dock 对话复用 `CrqAgentPanel`（global）；工坊/Plan 仍仅 Dock

Agent 对话 UI · DeepSeek 式（2026-06-06）
       → 共享 `agent-chat-ui.js` / `CrqChatUi`（浮层 + Dock 共用）
       → 用户气泡右对齐 · 助手左对齐 · 去掉 `你:`/`Agent:` 前缀
       → 滚动区左侧 **问题导航轨**（圆点 · 桌面 hover 预览 ±2 条问题 · 点击 scroll）
       → 推理默认 `<details>` 折叠；SSE 流式阶段临时展开 thinking
       → OpenSpec：`feat-agent-chat-ui`（T4 手动验收待勾选）

Ammonite SDK（2026-06-06）— crquant.sdk
       → R1  lifecycle + PortfolioBacktestLoop + ScalaScriptSession + momentum_top10.sc
       → R2  trade API（order/target/cancel）· handleOrder/Trade · userStore
       → R3  orderValue/Percent · 权重表 · rankExpr · log · avgCost · slippage
       → R4  Frequency.Minute · MinuteBarStore · sourceStale UI
       → R5  handleTick + MinuteTickReplay
       → R6  config.tickImmediate · tick 即时撮合
       → R7  RunMode.Live · PortfolioLiveLoop · live_paper run · UI「纸面 Live」
       → R8  M/D/T Facade（`SdkData`/`SdkModule`/`SdkTool` · `StrategyRuntime` · BigQuant 心智对齐）
       → D bulk  BigQuant D.*（tradingDays/historyData/features/factorValues）· FactorCatalog
       → M bulk  portfolio · general/derived/userFeatureExtractor · filter · join · transform · shift · cached · rankCrossSection
       → T.plot  PlotConverter → Highcharts JSON · `PlotInput`/`PlotParams` · T.record JSONL

T.plot Highcharts（2026-06-06）
       → `PlotConverter` + `PlotArtifact` v2 · candlestick/多列/panes
       → 策略页「图表」Tab · `highcharts-plot.js` · CDN Highstock
       → 无 T.plot 时回退最近回测净值（ResearchStore curve，非 T.plot 产物）

BigQuant 对齐（2026-06-06）
       → **M.trade W1**  prepare · ctx.options · D.canTrade/currentDt · T.record · orderLots
       → **M.trade W2**  T.scheduleFunction/DateRules · T.setCommission · volumeLimit · orderPriceField · autoCancelNonTradable
       → 研究链 A      M.transform · derived expr v2（shift/*）· M.cached · userFeatureExtractor（zscore/demean）

`.sc` 统一（2026-06-06）— 废弃 CrQ
       → 删除 CrQ 运行时（Parser/Interpreter/StrategyScriptRunner）
       → `StrategySourceStore` 仅 `.sc` · `StrategySdkRunner` 唯一执行路径
       → builtin：`momentum_top10.sc` · `momentum_sma.sc`
       → Agent `ScriptTools` + `SdkRegistry`（无 `.crq`）
```

| 模块 | 状态 |
|------|------|
| Qlib 直读 + DataJob/CSV 清理 | ✅ |
| 指数成分池 csi300 PIT | ✅ `PoolSource` · `PortfolioUniverse` |
| 数据总览 `/data` | ✅ `DataDashboard` |
| UC2.5 研究记录 R1–R3 | ✅ scan/backtest 存档 · 曲线 · trades · 笔记 · 对比 |
| 策略目录 S1–S3 | ✅ 列表/详情 · 默认 run bootstrap · KPI · scriptHash 提示 |
| **用户策略创建** | ✅ 目录创建 · B1 starter · 时间戳 id · AI propose · `UserStrategyCreateIntegration` |
| **全站 Agent 浮层 · scope 会话** | ✅ 策略/研究页原地改稿 · per-strategy session · `AgentScopeSessionIntegration` |
| **Agent 对话 UI（DeepSeek 式）** | 🔄 气泡 + 问题导航轨 · `CrqChatUi` · 浮层/Dock 已接入 · T4 手动验收 |
| **T.plot Highcharts** | ✅ DataFrame→JSON · 图表 Tab · 净值回退 · `StrategySdkPlotIntegration` |
| **SDK R1–R8** | ✅ `.sc` 回测 + tick + 纸面 Live + **M/D/T API** |
| **D/M bulk + 研究链 A** | ✅ prepare 链 · transform/cached · derived shift |
| **M.trade BigQuant** | ✅ W1/W2（lifecycle + 下单 + 调度/费率/成交量） |
| **`.sc` 统一（CrQ 废弃）** | ✅ 删 CrQ · 仅 `.sc` · `ScOnlySourceIntegration` |
| 策略工坊 + `EngineRegistry` | ✅ momentum · return |
| 测试 | ✅ `mill crquant.test` 338 全绿 |

---

## Roadmap

### Now — 收尾与验收（P0）

| 项 | 说明 |
|----|------|
| 手动 UC | 策略页：**运行回测** + **纸面 Live**（`.sc`）；**AI 浮层改稿**（不离开页面）；**对话 UI**（气泡 + 导航轨 + 流式推理折叠）；`/research` 见 `live_paper` run |
| 默认 run | 有 qlib：`mill crquant.runMain examples.strategyDefaultRunBootstrap` |
| OpenSpec 清理 | ✅ 主要 feat-* 已迁入 `archive/2026-06-06-*`；`changes/` 根目录若有残留副本可删 |
| 文档 | `docs/UI-USE-CASES-zh.md` 补 SDK M/D/T / Live / minute CSV / **M.trade 迁移** |

### Next — 研究 & 因子贯通（P1）

| 项 | 说明 |
|----|------|
| **`feat-research-run-detail`（S4）** | 研究详情 Tab 化 · `/research/runs/{id}` 独立路由（**推荐下一 OpenSpec**） |
| **策略目录 S5** | 月/年收益表 · 基准 α/β · 持仓快照 |
| Agent → `.sc` 模板 | ✅ `ScriptTools` / `SdkRegistry`；生成脚本须 `D.*`/`M.*`/`T.*` |
| `M.rankExpr` ↔ `FactorExpr` | ✅ `FactorCatalog` + `D.factorValues` |
| `MomentumFactor` ↔ `FactorExpr` | ✅ `scoreFromStore` / scan 同路径 |
| UC2 ↔ `StrategySpec` | ✅ scan 读 `factorId`；可继续深化多因子 UI |
| `EngineRegistry` 扩展 | 低波、RSI 等（PE 需另数据源） |
| OU + 双择时策略 | 参考 BigQuant；需 ADX · 指数择时 · 多因子合成（新 spec） |

### Later — SDK & 体验（P2）

| 项 | 说明 |
|----|------|
| **真实 Live 行情** | WebSocket `MarketFeed` 替换 `SimulatedPortfolioFeed` |
| tick 内 target 单 | `orderTarget*` 在 Live 模式 tick 撮合 |
| **M.trade W3** | `time_rules`（market_open/close）· 跨日分单追踪 · Stop/Limit 单 |
| ML / ranker 链 | labeler · stock_ranker · RF/SGD（BigQuant 保留设计） |
| L2 / 多账户 | BigQuant 差距项 |
| **`D.features` bulk 读** | ✅ `D.features` / `D.factorValues` / `FactorCatalog` |
| **T.plot 增强** | `options` 回调 · 研究页 plot Tab · 离线打包 Highcharts |
| UC1 | watchlist 在线编辑 |
| UC2 | 因子下拉、asOf 说明 |
| UC3 | 样本外区间；绩效曲线区间缩放 |
| UC4 | TopK 内 `SmaCross` |
| 策略页 | Scala 语法高亮 · 评论 Tab · **删除用户策略**（创建已交付）· ~~改稿跳转控制台~~ ✅ 已改浮层 |
| Quant Shell | Plan SSE、步骤在线编辑 · ~~全站 Agent 浮层~~ ✅ · ~~DeepSeek 式对话 UI~~ 🔄 T4 验收后归档 |

### Future — 数据与引擎（P3）

| 项 | 说明 |
|----|------|
| 涨跌停 / 停牌 | suspend/limit field；`D.canTrade` v1 用 volume=0 粗判 ✅ |
| 扩展 field | `factor` / `vwap` 进因子层（bin 有，Bar 未带） |
| 交易日历 | 回测严格对齐 `TradeCalendar` |
| 财务 PIT / 行业 | 依赖 qlib 扩展包或另 spec |
| Ammonite 运行时 | 当前 dotty 编译加载；可选真 Ammonite REPL 宿主 |

---

## 快速命令

```bash
cd /Users/meetai/source/quant/crquant
make run && make test

export QLIB_DATA_ROOT=~/Downloads/qlib_bin
mill crquant.runMain examples.StockSelectionScan 5 20240603 csi300
mill crquant.runMain examples.StockSelectionBacktest 5 csi300
mill crquant.runMain examples.strategyDefaultRunBootstrap   # 策略默认 run
mill crquant.runMain examples.MyCsvBacktest 600519
```

**UI**

| URL | 用途 |
|-----|------|
| http://127.0.0.1:8765/ | 控制台 UC0–UC4 |
| http://127.0.0.1:8765/data | 数据总览 |
| http://127.0.0.1:8765/strategies | 策略列表（内置 + 用户 · **+ 创建策略**） |
| http://127.0.0.1:8765/strategy?id=momentum_top10 | 策略详情（回测 + **图表** Tab + 纸面 Live + **AI 改稿浮层**） |
| http://127.0.0.1:8765/research | 研究记录（选中 Run → **AI 对话** 同策略 scope） |

**Agent 快捷**：任意页顶栏 **AI** · 键盘 **`/`** 或 **⌘K** 呼出浮层。

**API 示例**

```bash
# 创建用户策略（id 自动生成）
curl -X POST http://127.0.0.1:8765/api/strategies -H 'Content-Type: application/json' -d '{"title":"我的动量"}'
# 回测
curl -X POST http://127.0.0.1:8765/api/strategies/momentum_top10/run -d '{}'
# 纸面 Live（历史 tick 回放）
curl -X POST http://127.0.0.1:8765/api/strategies/momentum_top10/run -d '{"mode":"live"}'
# scope 会话（策略页 / 研究页自动 strategy:{id}）
curl -X POST http://127.0.0.1:8765/api/agent/session/scope -H 'Content-Type: application/json' -d '{"scopeKey":"strategy:momentum_top10"}'
# T.plot 列表
curl http://127.0.0.1:8765/api/strategies/momentum_top10/plots
```

**T.plot 脚本示例**

```scala
T.plot(ctx, PlotInput.PanelFp(panel), PlotParams(
  title = Some("因子"),
  instrument = Some("AAA"),
  y = Some(Seq("close_0")),
))
```

**易错**

- `data/` 只需 `universe/watchlist.txt`；无 `daily/qfq/`。
- 分钟 K 可选：`data/minute/{symbol}.csv` → 启用 `handleTick` / Live tick 回放。
- csi300 回测预载 ~900 只历史成分，较慢。
- 策略 KPI 来自 `data/research/strategies.json`，需 bootstrap 或页内运行。
- `sourceStale=true` 表示当前 `.sc` 与默认 run 的 `scriptHash` 不一致。
- **无 `.crq`**：CrQ 已删；策略只认 `data/strategies/{id}.sc` 或 builtin 模板。
- **用户策略**：`POST /api/strategies` 只需 `title`；id 为 `s_{毫秒}`；入门模板 `_starter.sc`（中文注释需 UTF-8 读资源，已修）。
- 已创建策略若注释乱码：源码 Tab → **重置为入门模板**。
- **脚本 API**：用 `D.isRebalanceDay(ctx)` / `M.rank` / `M.trade.*`；`prepare` 在 `initialize` 前跑一次。
- **研究 bulk**：`M.generalFeatureExtractor` → `derived` → `transform` → `filter`；缓存用 `M.cached` / `cachedGeneralFeatureExtractor`。
- Bar 读取：`D.history(data, sym, field, n)` — `data` 来自 `handleBar` 参数，不是 `ctx`。
- **图表 Tab**：`T.plot` = 用户自定义图；无自定义时显示**最近回测净值**（非 `defaultRunId` 也可用）。
- **分层**：绩效 Tab canvas 净值不变；图表 Tab 用 Highcharts（自定义 + 系统回退）。
- **Agent scope**：`strategy:{id}` 一策略一会话；换策略自动切会话；无策略上下文用 `global`（控制台 Dock 亦 global）。
- **改稿入口**：策略页 / 研究页 / 顶栏 **AI** 开浮层；勿再依赖 `/?strategyId=&dock=chat` 跳转（旧 URL 兼容进控制台后仍会开浮层）。
- 浮层内「新对话」= 清空**当前 scope** 的 turns，不是新建 global session。
- **对话 UI**：用户消息在**右侧**蓝气泡；左侧细圆点为**问题导航**（hover 仅预览问题摘要，不含回答；窄屏无 preview）。
- **推理块**：历史 turns 默认折叠「思考过程」；流式回复时 thinking 临时展开，结束后收进 `<details>`。

---

## 关键文档

| 文档 | 用途 |
|------|------|
| [openspec/specs/crquant.md](openspec/specs/crquant.md) | 系统真值 |
| [docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md](docs/superpowers/specs/2026-06-05-ammonite-sdk-design.md) | SDK 总设计（R8 前 `ctx.*` 历史） |
| [docs/superpowers/specs/2026-06-06-d-api-bigquant-align-design.md](docs/superpowers/specs/2026-06-06-d-api-bigquant-align-design.md) | D bulk 对齐 |
| [docs/superpowers/specs/2026-06-06-m-api-bigquant-align-design.md](docs/superpowers/specs/2026-06-06-m-api-bigquant-align-design.md) | M bulk 对齐 |
| [docs/superpowers/specs/2026-06-06-m-derived-join-t-plot-design.md](docs/superpowers/specs/2026-06-06-m-derived-join-t-plot-design.md) | derived/join/T.plot v1 |
| [docs/superpowers/specs/2026-06-06-t-plot-highcharts-design.md](docs/superpowers/specs/2026-06-06-t-plot-highcharts-design.md) | **T.plot Highcharts + UI** |
| [docs/superpowers/plans/2026-06-06-t-plot-highcharts.md](docs/superpowers/plans/2026-06-06-t-plot-highcharts.md) | T.plot 实现计划 |
| [docs/superpowers/specs/2026-06-06-sc-migration-design.md](docs/superpowers/specs/2026-06-06-sc-migration-design.md) | **`.sc` 统一 · CrQ 废弃** |
| [docs/superpowers/plans/2026-06-06-sc-migration.md](docs/superpowers/plans/2026-06-06-sc-migration.md) | sc-migration 实现计划 |
| [docs/superpowers/specs/2026-06-06-user-strategy-create-design.md](docs/superpowers/specs/2026-06-06-user-strategy-create-design.md) | **用户策略创建 + AI 改稿** |
| [docs/superpowers/specs/2026-06-06-agent-panel-scope-design.md](docs/superpowers/specs/2026-06-06-agent-panel-scope-design.md) | **全站 Agent 浮层 · scope 会话** |
| [docs/superpowers/specs/2026-06-06-agent-panel-modal-design.md](docs/superpowers/specs/2026-06-06-agent-panel-modal-design.md) | **居中 Glass Modal 浮层** |
| [docs/superpowers/specs/2026-06-06-agent-chat-ui-design.md](docs/superpowers/specs/2026-06-06-agent-chat-ui-design.md) | **DeepSeek 式对话 UI · 问题导航轨** |
| [docs/superpowers/plans/2026-06-06-agent-panel-scope.md](docs/superpowers/plans/2026-06-06-agent-panel-scope.md) | Agent 浮层实现计划 |
| [docs/superpowers/plans/2026-06-06-agent-chat-ui.md](docs/superpowers/plans/2026-06-06-agent-chat-ui.md) | Agent 对话 UI 实现计划 |
| [openspec/changes/feat-agent-chat-ui/](openspec/changes/feat-agent-chat-ui/) | **active** · 对话 UI（T4 手动验收） |
| [openspec/changes/archive/2026-06-06-feat-agent-panel-scope/](openspec/changes/archive/2026-06-06-feat-agent-panel-scope/) | agent-panel-scope 归档 |
| [openspec/changes/archive/2026-06-06-feat-user-strategy-create/](openspec/changes/archive/2026-06-06-feat-user-strategy-create/) | user-strategy-create 归档 |
| [openspec/changes/archive/2026-06-06-feat-sc-migration/](openspec/changes/archive/2026-06-06-feat-sc-migration/) | sc-migration 归档 |
| [openspec/changes/archive/2026-06-06-feat-t-plot-highcharts/](openspec/changes/archive/2026-06-06-feat-t-plot-highcharts/) | T.plot 归档 |
| [docs/superpowers/specs/2026-06-06-sdk-research-chain-a-design.md](docs/superpowers/specs/2026-06-06-sdk-research-chain-a-design.md) | transform/cached/expr v2 |
| [docs/superpowers/specs/2026-06-06-m-trade-bigquant-align-design.md](docs/superpowers/specs/2026-06-06-m-trade-bigquant-align-design.md) | **M.trade W1/W2** |
| [openspec/changes/archive/2026-06-06-feat-m-trade-bigquant-align/](openspec/changes/archive/2026-06-06-feat-m-trade-bigquant-align/) | M.trade 归档 |
| [openspec/changes/archive/2026-06-06-feat-sdk-research-chain-a/](openspec/changes/archive/2026-06-06-feat-sdk-research-chain-a/) | 研究链 A 归档 |
| [docs/superpowers/specs/2026-06-06-mdt-namespace-design.md](docs/superpowers/specs/2026-06-06-mdt-namespace-design.md) | **R8 M/D/T Facade 设计** |
| [docs/superpowers/plans/2026-06-06-mdt-namespace.md](docs/superpowers/plans/2026-06-06-mdt-namespace.md) | R8 实现计划 |
| [openspec/changes/archive/2026-06-06-feat-ammonite-sdk-r7/](openspec/changes/archive/2026-06-06-feat-ammonite-sdk-r7/) | Live 纸面归档 |
| [openspec/changes/archive/2026-06-06-feat-strategy-script/](openspec/changes/archive/2026-06-06-feat-strategy-script/) | CrQ 脚本（已被 sc-migration 取代） |
| [docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md](docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md) | UC2.5 研究记录 |
| [docs/superpowers/specs/2026-06-05-strategy-catalog-design.md](docs/superpowers/specs/2026-06-05-strategy-catalog-design.md) | 策略目录四 Tab |
| [docs/USAGE-zh.md](docs/USAGE-zh.md) | 命令速查 |

**OpenSpec 状态**：active **`feat-agent-chat-ui`**（DeepSeek 式对话 · T4 手动验收后 archive）。最近归档：`feat-agent-panel-scope` · `feat-user-strategy-create` · `feat-sc-migration` 等见 `openspec/changes/archive/2026-06-06-*`。

---

## 关键源码

| 路径 | 职责 |
|------|------|
| `crquant/src/crquant/sdk/` | **SDK 包**（lifecycle · context · loop · runner） |
| `crquant/src/crquant/sdk/StrategySdkRunner.scala` | `.sc` 回测 + Live 入口 |
| `crquant/src/crquant/sdk/PortfolioBacktestLoop.scala` | 日 K 回测事件循环 |
| `crquant/src/crquant/sdk/PortfolioLiveLoop.scala` | 纸面 Live tick 循环 |
| `crquant/src/crquant/sdk/ScalaScriptSession.scala` | dotty 编译加载 `.sc` |
| `crquant/src/crquant/sdk/SdkData.scala` | **`object D`** — 日历 · Bar 读 |
| `crquant/src/crquant/sdk/SdkModule.scala` | **`object M`** — rank · `M.trade` · `M.run` |
| `crquant/src/crquant/sdk/DDataHub.scala` | D bulk（features/factorValues） |
| `crquant/src/crquant/sdk/MResearch.scala` | M bulk 研究链 |
| `crquant/src/crquant/sdk/PortfolioTradeGateway.scala` | 下单队列 · volumeLimit · autoCancel |
| `crquant/src/crquant/sdk/ScheduleRule.scala` | schedule_function date_rules |
| `crquant/src/crquant/research/RecordArtifact.scala` | T.record JSONL |
| `crquant/test/src/crquant/sdk/StrategySdkTradeW2Integration.scala` | M.trade W2 集成测 |
| `crquant/src/crquant/sdk/SdkTool.scala` | **`object T`** — plot · record · setCommission · DateRules |
| `crquant/src/crquant/sdk/PlotConverter.scala` | FeaturePanel/HistoryPanel → Highcharts JSON |
| `crquant/src/crquant/sdk/PlotArtifact.scala` | plot v1/v2 写盘 · list · 安全文件名 |
| `crquant/src/crquant/sdk/SdkRegistry.scala` | Agent API 文档 JSON（M/D/T 树） |
| `cragent/session/SessionStore.scala` | 多轮 session · **scopeKey** · `activateScope` |
| `crquant/resources/ui/assets/agent-chat-ui.js` | **`CrqChatUi`** · 气泡渲染 · 问题导航轨 · scroll 跳转 |
| `crquant/resources/ui/assets/agent-chat-ui.css` | DeepSeek 式对话布局 · nav preview |
| `crquant/resources/ui/assets/agent-panel.js` | 全站 AI 浮层 · stream chat · pending · scope 切换 |
| `crquant/resources/ui/assets/agent-panel.css` | 居中 Glass Modal 浮层壳 |
| `crquant/resources/ui/assets/nav.js` | 顶栏 **AI** · 加载 chat-ui + agent-panel |
| `crquant/src/crquant/ui/AgentSessionHandler.scala` | `/api/agent/session/scope` · `/reset` |
| `crquant/test/src/crquant/ui/AgentScopeSessionIntegration.scala` | scope 会话集成测 |
| `crquant/resources/ui/assets/highcharts-plot.js` | 图表 Tab 渲染 · v1 适配 · 净值回退 |
| `crquant/test/src/crquant/sdk/StrategySdkPlotIntegration.scala` | T.plot 集成测 |
| `crquant/resources/strategies/_starter.sc` | 用户新建 B1 入门模板（中文注释） |
| `crquant/resources/strategies/momentum_top10.sc` | 内置 SDK 模板（动量 Top10） |
| `crquant/resources/strategies/momentum_sma.sc` | 内置 SDK 模板（动量 Top5） |
| `crquant/src/crquant/script/UserStrategyStore.scala` | 用户策略元数据 · 时间戳 id · create |
| `crquant/src/crquant/script/StrategySourceStore.scala` | `.sc` 读写 · builtin / 用户副本（UTF-8 资源） |
| `crquant/src/crquant/agent/ScriptTools.scala` | Agent 读/校验/提议/创建 `.sc` |
| `crquant/test/src/crquant/script/UserStrategyCreateIntegration.scala` | 用户策略创建集成测 |
| `crquant/test/src/crquant/script/ScOnlySourceIntegration.scala` | `.sc` only 集成测 |
| `crquant/resources/ui/strategies.html` | 策略列表 · **+ 创建策略** |
| `crquant/src/crquant/data/DataHub.scala` | 数据门面 |
| `crquant/src/crquant/research/ResearchStore.scala` | run（backtest / **live_paper**）持久化 |
| `crquant/src/crquant/workshop/StrategyRunner.scala` | `.sc` SDK 路由 · `mode=live` |
| `crquant/src/crquant/ui/StrategyBackend.scala` | `/api/strategies/*` |
| `crquant/resources/ui/strategy.html` | 策略详情 · **图表 Tab** · 回测 + 纸面 Live · **AI 改稿浮层** |
| `crquant/resources/ui/research.html` | 研究列表 · Run 详情 · **AI 对话（strategy scope）** |

---

## 决策锚点

| 问题 | 结论 |
|------|------|
| 日线源 | Qlib bin 直读，无 CSV 中间层 |
| Bar 语义 | 后复权归一化（首日 close=1.0） |
| 股票池 | watchlist 开发；instruments + 调仓日 PIT 生产研究 |
| **策略源码** | **`.sc` + `import crquant.sdk._`**（CrQ `.crq` 已废弃删除） |
| **用户策略** | 目录创建 · id=`s_{ms}` · `user-index.json`；Agent `propose_create` 可指定 id |
| **Agent 会话** | **scope**：`strategy:{id}` 一策略一会话 · `global` 通用；持久化 `~/.squant/memory.json` |
| **策略 API** | **M/D/T Facade**（`D.*`/`M.*`/`T.*`）；`ctx.options`/`userStore`/`prepare` |
| 撮合模型 | 日 K：登记 → **T+1 开盘**（buy=open/sell=close 可配）；volumeLimit 分单；Live/tickImmediate 即时 |
| 策略绩效 | ResearchStore run（`backtest` / `live_paper`）；`scriptHash` 追踪源码版本 |
| 因子 | `M.rank` / `M.rankExpr` + **bulk** `D.factorValues`/`M.generalFeatureExtractor` |
| **T.plot** | 用户自定义 Highcharts JSON；无自定义时 UI 回退 ResearchStore 净值 |
| BigQuant 差距 | ML labeler/ranker · `time_rules` · Equity 对象 · 后复权切换 · `M.multi_strategy_analysis` · T.plot `options` 回调 |
| Live | R7 = **历史 tick 纸面**；真 WebSocket 行情 = P2 |
