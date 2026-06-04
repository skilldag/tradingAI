# 横截面智能选股（Stock Selection）设计

**目标**：在 crquant 内实现可回测的 **横截面选股**（买卖什么），与现有单票 **择时**（`SmaCross` / `Cerebro`）分离；分两阶段交付 **C**：先研究排名输出，再组合调仓回测。

**参照**：多因子选股通用链 `因子 → 合成 → 截面排序 → topK`；第一版仅 **价量因子**，小股票池，不接券商 API。

**依赖**：[2026-06-04-quant-data-near-live-design.md](./2026-06-04-quant-data-near-live-design.md)（`DataCatalog`、`daily/qfq`、`TradeCalendar`、`AShareBroker`）

---

## 1. 非目标

- 全 A 股 5000+ 横截面扫描（无批量 qfq 与算力前不做）
- ML / 深度学习选股
- 行业中性、风格中性、IC 加权合成（接口可预留，第一版不实现）
- 估值因子（PE/PB）自动化拉取（需 Tushare 2000+ `daily_basic` 或手工 CSV，列为二期）
- TypeScript / 可视化前端（输出 CSV + 控制台即可）
- 与 `LiveEngine` / 券商下单对接

---

## 2. 架构

```text
data/universe/watchlist.txt
        │
        ▼
   Universe.load ──► 校验 manifest 存在 qfq
        │
        ▼
 DataCatalog.loadMany(symbols, Qfq) ──► Map[String, TimeSeries]
        │
        ▼
 Factor.score(symbol, bars, asOf) ──► Option[Double]   # 第一版: MomentumFactor(20)
        │
        ▼
 CrossSectionRank ──► topK + 全表排名
        │
        ├─► Phase A: SelectionRunner → println + selection_YYYYMMDD.csv
        └─► Phase B: PortfolioBacktest → 组合权益曲线 + 换手统计
```

**原则**

- 选股 **只读本地 qfq**；不 runtime 调 Tushare。
- 缺数据标的 **跳过** 并记录，不中断整池计算。
- 与 `ParallelBacktest` 区别：并行回测是「每票独立策略」；选股是 **同一调仓日横截面比较**。

---

## 3. 股票池（Universe）

**第一版默认**：`data/universe/watchlist.txt`（模板约 10 只大盘流动性标的，用户可改）。

格式：每行一个六位代码，`#` 开头为注释，空行忽略。

```text
# crquant starter watchlist
000001
600519
600036
601318
000858
002594
601012
300750
600900
601888
```

**校验**（`Universe.load`）

- 至少 2 只有效代码（否则无法横截面排序）。
- 对每只检查 `DataCatalog.resolvePath(sym, Qfq)` 文件存在；缺失列入 `skipped` 报告。

**二期扩展**：`hs300.txt` 等指数成分文件，加载逻辑相同，不新增存储格式。

---

## 4. 因子层

### 4.1 接口

```scala
trait Factor:
  def name: String
  /** 在 asOf 日（含）之前的 bars 上计算；数据不足返回 None */
  def score(series: TimeSeries, asOf: Instant): Option[Double]
```

### 4.2 第一版实现：`MomentumFactor`

- 参数：`lookbackDays` 默认 20（交易日用 bar 下标，要求 `bars` 在 `asOf` 前至少有 lookback+1 根）。
- 公式：`close(asOf) / close(asOf - lookback) - 1`（使用 qfq `close`）。
- **解释**：得分越高 = 近期涨幅越大 = 动量选股。

### 4.3 合成（第一版）

- 单因子，**不合成**；`CompositeFactor` trait 预留，默认不注册。

### 4.4 二期因子（仅设计占位）

| 因子 | 数据 |
|------|------|
| `EarningsYieldFactor` (1/PE) | `daily_basic` 或 `data/factors/pe.csv` |
| `LowVolFactor` | qfq 收益率标准差 |
| `LiquidityFactor` | 成交额均值 |

---

## 5. 横截面排序

`CrossSectionRank.rank(scores: Map[String, Double], topK: Int): RankResult`

- 按 `score` **降序**；`NaN` / 缺失不参与。
- `topK` = 买入候选数量（默认 5）；若有效标的数 < topK，则取全部有效标的。
- 输出：`RankResult(asOf, ranked: Vector[(symbol, score, rank)], top: Vector[String], skipped: Vector[String])`

**百分位**：第一版用固定 `topK`；池子 > 100 只时可加 `topPct` 参数（二期）。

---

## 6. 阶段 A — 研究输出（SelectionRunner）

**入口**：`examples.StockSelectionScan` 或 `crquant.selection.SelectionRunner`

**CLI 参数**

| 参数 | 默认 | 说明 |
|------|------|------|
| `asOf` | 池内最新公共交易日 | `YYYYMMDD` |
| `topK` | 5 | |
| `lookback` | 20 | 动量窗口 |
| `universe` | `data/universe/watchlist.txt` | |

**输出**

1. 控制台：日期、因子名、topK 列表及分数。
2. 文件：`data/universe/selection_YYYYMMDD.csv`

```text
rank,symbol,score,factor
1,002594,0.1523,momentum20
...
```

**集成测试**：`CrossSectionRankSpec` 或 `MomentumFactorSpec` — **单函数**，固定小样本 Vector[Bar]，不依赖外网。

---

## 7. 阶段 B — 组合回测（PortfolioBacktest）

### 7.1 调仓规则（第一版）

- **频率**：每月 **第一个交易日**（按 `TradeCalendar`；若无日历则用各标的 bar 日期交集的月初第一个 bar）。
- **信号时点**：调仓日当日 bar 的 `onBar` 等价逻辑 — 用 **该日 close** 算因子（与 `Cerebro` 一致：信号已知于收盘）。
- **成交时点**：**下一交易日 open** 买入/卖出（复用 `AShareBroker` + 与 `Cerebro` 相同的 `fillAtOpen` 顺序）。

### 7.2 持仓与权重

- **等权**：目标持仓 `topK` 只，每只目标市值 ≈ `总权益 / topK`。
- **股数**：`floor(targetValue / price / lotSize) * lotSize`，不足一手则跳过该标的。
- **换仓**：全量调仓 — 卖出不在新 topK 中的持仓，买入新进入 topK 的标的（简化，第一版不做渐进调仓）。

### 7.3 资金

- 初始现金默认 `100_000`（与 `Cerebro` 一致）。
- `AShareCostConfig` 从 `data/meta/costs.json` 加载；`useAShareRules = true`。

### 7.4 输出

- `PortfolioBacktestResult`：`equityCurve`、`rebalanceLog`（每次 topK）、`stats`（总收益、夏普、换手次数）。
- 示例：`examples.StockSelectionBacktest`

### 7.5 与单票择时关系

- **不合并**为单一 `Strategy` 第一版。
- 文档说明：可先选股再对 topK 内个股跑 `SmaCross`（二期 `FilteredUniverse`）。

---

## 8. 数据与 `DataCatalog` 扩展

### 8.1 `Universe`

```scala
object Universe:
  def load(path: Path): UniverseResult  // symbols + skipped
```

### 8.2 `DataCatalog.loadMany`

```scala
def loadMany(
  symbols: Seq[String],
  adjust: AdjustKind = Qfq,
  alignCalendar: Option[TradeCalendar] = None
): Map[String, TimeSeries]
```

- 缺文件标的跳过，不抛异常中断。
- `alignCalendar` 可选：对齐到交易日（与 near-live spec §8 一致）。

### 8.3 批量拉数（运维，非本模块代码）

- 脚本 `scripts/fetch-watchlist-qfq.sh`：循环 `fetch-daily-curl.sh`（二期任务，可在 plan 中列 TODO）。
- 第一版文档要求用户自行保证 watchlist 内每只已有 qfq。

---

## 9. 包结构（建议）

```text
crquant/selection/
  Factor.scala
  MomentumFactor.scala
  CrossSectionRank.scala
  Universe.scala
  SelectionRunner.scala
  PortfolioBacktest.scala
  RankResult.scala
crquant/examples/
  StockSelectionScan.scala
  StockSelectionBacktest.scala
data/universe/
  watchlist.txt          # 模板提交或文档生成说明（data/ 在 gitignore 时放 scripts/template-watchlist.txt）
```

**方法数**：每类遵守 codegen 规范；`PortfolioBacktest` 逻辑过长则拆 `RebalancePlanner`。

---

## 10. 测试

| 文件 | 内容 |
|------|------|
| `MomentumFactorSpec` | 已知价格序列 → 动量分数 |
| `CrossSectionRankSpec` | 3 标的分数 → top2 顺序 |
| `UniverseSpec` | 解析 watchlist、跳过注释 |
| `PortfolioBacktestSpec` | 2～3 标的合成 bars + 2 次调仓 → 权益曲线非空、换手 ≥ 1 |

**禁止**：外网拉数；**集成测试每文件一个 `test(...)`**。

---

## 11. 易错点

| 点 | 说明 |
|----|------|
| 用 raw 算动量 | 除权跳空污染排名 → **必须 qfq** |
| 未来函数 | 因子只能用 `asOf` 及之前 bar；调仓成交在 **次日 open** |
| 池子过小 | topK=5 但有效标的 3 只 → 允许，文档说明 |
| 东财 qfq 不齐 | 先 `skipped` 报告，再补拉数 |
| 动量 = 追涨 | 回测可能高位接盘；样本外、换池验证 |

---

## 12. 验收标准

**阶段 A**

- [ ] `watchlist.txt` 模板 + `Universe.load`
- [ ] `MomentumFactor` + `CrossSectionRank` + `SelectionRunner`
- [ ] 指定 `asOf` 输出 topK CSV 与控制台
- [ ] `mill crquant.test` 通过新增 spec

**阶段 B**

- [ ] `DataCatalog.loadMany`
- [ ] `PortfolioBacktest` 月度调仓、等权、AShare 规则
- [ ] `StockSelectionBacktest` 示例可运行（依赖本地 qfq 数据）
- [ ] README 增加「智能选股」小节

---

## 13. 与引用框架的对照

| 通用说法 | 本设计 |
|----------|--------|
| 特征提取 | `Factor.score` |
| 因子合成 | 第一版省略；trait 预留 |
| 截面排序 | `CrossSectionRank` |
| 买入前 N | `topK` 固定只数 |
| 调仓清单 | `selection_YYYYMMDD.csv` |
| 资金管理 | 等权 + lotSize |
| 风险管理 | 二期（行业、最大单票权重） |

---

## 14. 文档与后续

- 实现计划：`docs/superpowers/plans/2026-06-05-stock-selection.md`（用户批准本 spec 后由 writing-plans 生成）
- `D-8-quant-data-design.md` 增加指向本 spec 的链接
- 因子/PE 扩展：独立 change，不阻塞 P0
