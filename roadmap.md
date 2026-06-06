# crquant Roadmap

> 最后更新：2026-06-06（+ **T.plot Highcharts** · 策略页图表 Tab · commit `96f75a5`）· 仓库：`/Users/meetai/source/quant/crquant`  
> 新 session 入口：[openspec/specs/crquant.md](openspec/specs/crquant.md)

---

## 产品定稿

| 项 | 结论 |
|----|------|
| 入口 | `make run` → http://127.0.0.1:8765/ |
| 导航 | 控制台 · 数据总览 · **策略** · **研究** |
| 数据 | `QLIB_DATA_ROOT` → `DataHub` 直读 bin；**无 CSV 热路径** |
| 股票池 | 默认 `watchlist.txt`；UC2/UC3 可选 `instruments`（csi300 等，调仓日 PIT） |
| 写盘 | `data/universe/**`（pending 确认）+ `data/research/**`（run/curve/trades）+ `data/strategies/plots/**`（T.plot） |
| Agent | Dock + SSE + session（`~/.squant`） |
| **策略源码** | **`.sc` + `crquant.sdk`**（`D.*` / `M.*` / `T.*` Facade）；`.crq` CrQ 只读兼容 |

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
```

| 模块 | 状态 |
|------|------|
| Qlib 直读 + DataJob/CSV 清理 | ✅ |
| 指数成分池 csi300 PIT | ✅ `PoolSource` · `PortfolioUniverse` |
| 数据总览 `/data` | ✅ `DataDashboard` |
| UC2.5 研究记录 R1–R3 | ✅ scan/backtest 存档 · 曲线 · trades · 笔记 · 对比 |
| 策略目录 S1–S3 | ✅ 列表/详情 · 默认 run bootstrap · KPI · scriptHash 提示 |
| **T.plot Highcharts** | ✅ DataFrame→JSON · 图表 Tab · 净值回退 · `StrategySdkPlotIntegration` |
| **SDK R1–R8** | ✅ `.sc` 回测 + tick + 纸面 Live + **M/D/T API** |
| **D/M bulk + 研究链 A** | ✅ prepare 链 · transform/cached · derived shift |
| **M.trade BigQuant** | ✅ W1/W2（lifecycle + 下单 + 调度/费率/成交量） |
| 策略工坊 + `EngineRegistry` | ✅ momentum · return |
| CrQ 脚本（过渡） | ✅ 冻结；无 `.sc` 时 fallback |
| 测试 | ✅ `mill crquant.test` 全绿 |

---

## Roadmap

### Now — 收尾与验收（P0）

| 项 | 说明 |
|----|------|
| 手动 UC | 策略页：**运行回测** + **纸面 Live**（`.sc`）；`/research` 见 `live_paper` run |
| 默认 run | 有 qlib：`mill crquant.runMain examples.strategyDefaultRunBootstrap` |
| OpenSpec archive | `feat-ammonite-sdk` · `feat-ammonite-sdk-r2` · `feat-ammonite-sdk-r7` · `feat-strategy-script` · **feat-t-plot-highcharts**；**D/M bulk · M.trade · research-chain-a · m-derived-join-t-plot** 可归档 |
| 文档 | `docs/UI-USE-CASES-zh.md` 补 SDK M/D/T / Live / minute CSV / **M.trade 迁移** |

### Next — 研究 & 因子贯通（P1）

| 项 | 说明 |
|----|------|
| **策略目录 S4–S5** | 研究详情 Tab 化 · `/research/runs/{id}`；月/年收益表 · 基准 α/β · 持仓快照 |
| Agent → `.sc` 模板 | `ScriptTools` / `SdkRegistry` 已输出 M/D/T 文档；Agent 生成脚本须用 `D.*`/`M.*` |
| `M.rankExpr` ↔ `FactorExpr` | ✅ `FactorCatalog` + `D.factorValues` |
| `MomentumFactor` ↔ `FactorExpr` | ✅ `scoreFromStore` / scan 同路径 |
| UC2 ↔ `StrategySpec` | scan 按 Spec 的 factor / topK，非硬编码动量 |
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
| 策略页 | Scala 语法高亮 · 评论 Tab · 用户自建策略 CRUD |
| Quant Shell | Plan SSE、步骤在线编辑 |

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
| http://127.0.0.1:8765/strategies | 策略列表 |
| http://127.0.0.1:8765/strategy?id=momentum_top10 | 策略详情（回测 + **图表** Tab + 纸面 Live） |
| http://127.0.0.1:8765/research | 研究记录 |

**API 示例**

```bash
# 回测
curl -X POST http://127.0.0.1:8765/api/strategies/momentum_top10/run -d '{}'
# 纸面 Live（历史 tick 回放）
curl -X POST http://127.0.0.1:8765/api/strategies/momentum_top10/run -d '{"mode":"live"}'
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
- **脚本 API**：用 `D.isRebalanceDay(ctx)` / `M.rank` / `M.trade.*`；`prepare` 在 `initialize` 前跑一次。
- **研究 bulk**：`M.generalFeatureExtractor` → `derived` → `transform` → `filter`；缓存用 `M.cached` / `cachedGeneralFeatureExtractor`。
- Bar 读取：`D.history(data, sym, field, n)` — `data` 来自 `handleBar` 参数，不是 `ctx`。
- **图表 Tab**：`T.plot` = 用户自定义图；无自定义时显示**最近回测净值**（非 `defaultRunId` 也可用）。
- **分层**：绩效 Tab canvas 净值不变；图表 Tab 用 Highcharts（自定义 + 系统回退）。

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
| [openspec/changes/feat-t-plot-highcharts/](openspec/changes/feat-t-plot-highcharts/) | T.plot change（已完成） |
| [docs/superpowers/specs/2026-06-06-sdk-research-chain-a-design.md](docs/superpowers/specs/2026-06-06-sdk-research-chain-a-design.md) | transform/cached/expr v2 |
| [docs/superpowers/specs/2026-06-06-m-trade-bigquant-align-design.md](docs/superpowers/specs/2026-06-06-m-trade-bigquant-align-design.md) | **M.trade W1/W2** |
| [openspec/changes/feat-m-trade-bigquant-align/](openspec/changes/feat-m-trade-bigquant-align/) | M.trade change（W1/W2 完成） |
| [openspec/changes/feat-sdk-research-chain-a/](openspec/changes/feat-sdk-research-chain-a/) | 研究链 A change |
| [docs/superpowers/specs/2026-06-06-mdt-namespace-design.md](docs/superpowers/specs/2026-06-06-mdt-namespace-design.md) | **R8 M/D/T Facade 设计** |
| [docs/superpowers/plans/2026-06-06-mdt-namespace.md](docs/superpowers/plans/2026-06-06-mdt-namespace.md) | R8 实现计划 |
| [openspec/changes/feat-ammonite-sdk-r7/](openspec/changes/feat-ammonite-sdk-r7/) | Live 纸面（待 archive） |
| [openspec/changes/archive/2026-06-05-feat-ammonite-sdk-r3/](openspec/changes/archive/2026-06-05-feat-ammonite-sdk-r3/) | R3 归档 |
| [docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md](docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md) | UC2.5 研究记录 |
| [docs/superpowers/specs/2026-06-05-strategy-catalog-design.md](docs/superpowers/specs/2026-06-05-strategy-catalog-design.md) | 策略目录四 Tab |
| [docs/USAGE-zh.md](docs/USAGE-zh.md) | 命令速查 |

**OpenSpec 待 archive**：`feat-ammonite-sdk` · `feat-ammonite-sdk-r2` · `feat-ammonite-sdk-r7` · `feat-strategy-script` · **`feat-t-plot-highcharts`** · `feat-d-api-bigquant-align` · `feat-m-api-bigquant-align` · `feat-m-derived-join-t-plot` · `feat-sdk-research-chain-a` · `feat-m-trade-bigquant-align` · `feat-qlib-direct-read` · `feat-qlib-data-cleanup` · `feat-instrument-universe` · `feat-strategy-research-journal`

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
| `crquant/resources/ui/assets/highcharts-plot.js` | 图表 Tab 渲染 · v1 适配 · 净值回退 |
| `crquant/test/src/crquant/sdk/StrategySdkPlotIntegration.scala` | T.plot 集成测 |
| `crquant/resources/strategies/momentum_top10.sc` | 内置 SDK 模板（D/M 写法） |
| `crquant/src/crquant/data/DataHub.scala` | 数据门面 |
| `crquant/src/crquant/research/ResearchStore.scala` | run（backtest / **live_paper**）持久化 |
| `crquant/src/crquant/workshop/StrategyRunner.scala` | `.sc` / `.crq` 路由 · `mode=live` |
| `crquant/src/crquant/ui/StrategyBackend.scala` | `/api/strategies/*` |
| `crquant/resources/ui/strategy.html` | 策略详情 · **图表 Tab** · 回测 + 纸面 Live |

---

## 决策锚点

| 问题 | 结论 |
|------|------|
| 日线源 | Qlib bin 直读，无 CSV 中间层 |
| Bar 语义 | 后复权归一化（首日 close=1.0） |
| 股票池 | watchlist 开发；instruments + 调仓日 PIT 生产研究 |
| **策略源码** | **`.sc` + `import crquant.sdk._`**；CrQ 过渡只读 |
| **策略 API** | **M/D/T Facade**（`D.*`/`M.*`/`T.*`）；`ctx.options`/`userStore`/`prepare` |
| 撮合模型 | 日 K：登记 → **T+1 开盘**（buy=open/sell=close 可配）；volumeLimit 分单；Live/tickImmediate 即时 |
| 策略绩效 | ResearchStore run（`backtest` / `live_paper`）；`scriptHash` 追踪源码版本 |
| 因子 | `M.rank` / `M.rankExpr` + **bulk** `D.factorValues`/`M.generalFeatureExtractor` |
| **T.plot** | 用户自定义 Highcharts JSON；无自定义时 UI 回退 ResearchStore 净值 |
| BigQuant 差距 | ML labeler/ranker · `time_rules` · Equity 对象 · 后复权切换 · `M.multi_strategy_analysis` · T.plot `options` 回调 |
| Live | R7 = **历史 tick 纸面**；真 WebSocket 行情 = P2 |
