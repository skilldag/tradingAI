# crquant Roadmap

> 最后更新：2026-06-05（+UC2.5 研究记录 spec）· 仓库：`/Users/meetai/source/quant/crquant`  
> 新 session 入口：[openspec/specs/crquant.md](openspec/specs/crquant.md)

---

## 产品定稿

| 项 | 结论 |
|----|------|
| 入口 | `make run` → http://127.0.0.1:8765/ |
| 数据 | `QLIB_DATA_ROOT` → `DataHub` 直读 bin；**无 CSV 热路径** |
| 股票池 | 默认 `watchlist.txt`；UC2/UC3 可选 `instruments`（csi300 等，调仓日 PIT） |
| 写盘 | `data/universe/**`（pending 确认）+ `data/research/**`（研究记录）；行情只读 |
| Agent | Dock + SSE + session（`~/.squant`） |

---

## 已交付（Baseline）

```text
qlib_bin
  calendars/day.txt
  instruments/*.txt
  features/{code}/*.day.bin
       → QlibFieldStore + CalendarIndex
       → DataHub / FactorExpr / ExprEval
       → SelectionRunner · PortfolioBacktest（PIT universeOn）
       → LocalUiServer UC0–UC4 + /data dashboard
```

- Qlib 直读、DataJob/CSV 清理、指数成分池（`feat-instrument-universe`）
- 策略工坊 + `EngineRegistry`（动量模板）
- `mill crquant.test` 全绿

---

## Roadmap

### Now — 收尾与验收（P0）

| 项 | 说明 |
|----|------|
| 手动 UC | `make run` → `/data` · UC2 scan(csi300) · UC3 backtest(csi300) |
| OpenSpec archive | `feat-qlib-direct-read` · `feat-qlib-data-cleanup` · `feat-instrument-universe` |
| 文档 | `docs/UI-USE-CASES-zh.md` 补 UC1.5 / 直读 / pool |

### Next — 策略研究 + 因子贯通（P1）

| 项 | 说明 |
|----|------|
| **UC2.5 研究记录** | scan/backtest 自动存档；参数/指标/曲线/笔记；Agent session 链接；多 run 对比（见 spec） |
| `MomentumFactor` → `FactorExpr.Return` | 选股与 `DataHub.evalCross` 统一 |
| UC2 ↔ `StrategySpec` | scan 按 Spec 的 factor / topK，非硬编码动量 |
| Agent → StrategySpec | 对话结果写回工坊配置 |
| `EngineRegistry` 扩展 | 低波、RSI 等（PE 需另数据源） |

### Later — 体验与 UC 完善（P2）

| 项 | 说明 |
|----|------|
| UC1 | watchlist 在线编辑 |
| UC2 | 因子下拉、asOf 说明 |
| UC3 | 样本外区间（净值曲线迁至 UC2.5 研究页） |
| UC4 | TopK 内 `SmaCross` |
| Quant Shell | Plan SSE（替 2s 轮询）、步骤在线编辑 |
| UI pool | 下拉从 `InstrumentIndex.listNames` 动态填充 |

### Future — 数据与引擎（P3）

| 项 | 说明 |
|----|------|
| 涨跌停 / 停牌 | suspend/limit field 或 `volume=0` 粗判 |
| 扩展 field | `factor` / `vwap` 进因子层（bin 有，Bar 未带） |
| 交易日历 | 回测严格对齐 `TradeCalendar` |
| 财务 PIT / 行业 | 依赖 qlib 扩展包或另 spec |

---

## 快速命令

```bash
cd /Users/meetai/source/quant/crquant
make run && make test

export QLIB_DATA_ROOT=~/Downloads/qlib_bin
mill crquant.runMain examples.StockSelectionScan 5 20240603 csi300
mill crquant.runMain examples.StockSelectionBacktest 5 csi300
mill crquant.runMain examples.MyCsvBacktest 600519
```

**易错**：`data/` 只需 `universe/watchlist.txt`；无 `daily/qfq/`、无 `manifest.json`。csi300 回测预载 ~900 只历史成分，较慢。

---

## 关键文档

| 文档 | 用途 |
|------|------|
| [openspec/specs/crquant.md](openspec/specs/crquant.md) | 系统真值 |
| [docs/superpowers/specs/2026-06-05-qlib-data-provider-design.md](docs/superpowers/specs/2026-06-05-qlib-data-provider-design.md) | Qlib 直读 |
| [docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md](docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md) | UC2.5 研究记录 |
| [openspec/changes/feat-instrument-universe/](openspec/changes/feat-instrument-universe/) | 指数池（done，待 archive） |
| [docs/USAGE-zh.md](docs/USAGE-zh.md) | 命令速查 |

**OpenSpec 待 archive**：`feat-qlib-direct-read` · `feat-qlib-data-cleanup` · `feat-instrument-universe`

---

## 关键源码

| 路径 | 职责 |
|------|------|
| `crquant/src/crquant/data/DataHub.scala` | 数据门面 |
| `crquant/src/crquant/data/provider/QlibFieldStore.scala` | bin → AlignedSeries |
| `crquant/src/crquant/data/provider/CalendarIndex.scala` | 日历下标 |
| `crquant/src/crquant/data/qlib/InstrumentIndex.scala` | 指数成分 PIT |
| `crquant/src/crquant/data/expr/` | FactorExpr · ExprEval |
| `crquant/src/crquant/selection/PoolSource.scala` | Watchlist \| Instrument |
| `crquant/src/crquant/selection/PortfolioUniverse.scala` | 回测 universeOn |
| `crquant/src/crquant/selection/SelectionRunner.scala` | 横截面 scan |
| `crquant/src/crquant/selection/PortfolioBacktest.scala` | 组合回测 |
| `crquant/src/crquant/research/`（待建） | ResearchStore · run/curve JSON |
| `crquant/resources/ui/research.html`（待建） | 研究列表 · 对比 · 笔记 |

---

## 决策锚点

| 问题 | 结论 |
|------|------|
| 日线源 | Qlib bin 直读，无 CSV 中间层 |
| Bar 语义 | 后复权归一化（首日 close=1.0） |
| 股票池 | watchlist 开发；instruments + 调仓日 PIT 生产研究 |
| 因子 | B 档 Expr 已有；动量算子待统一 |
