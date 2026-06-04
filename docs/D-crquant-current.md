# crquant 当前设计（精简）

## 架构
```
data → indicators → backtest (Cerebro)
                 ↘ optimize (并行/网格)
                 ↘ dsl (def_strategy)
                 ↘ live (tick + RiskMonitor)
```

## 核心类
- `TimeSeries` / `DataLoader` — CSV 行情
- `DataCatalog` + `data/manifest.json` — 统一路径 `data/daily/raw|qfq/{symbol}.csv`
- `tushare.TushareFetcher` — 非复权 → `daily/raw/`（`TUSHARE_TOKEN`，123 积分）
- `tushare.TushareProBarFetcher` — 前复权 → `daily/qfq/`（需 2000+ 积分）
- `AShareBroker` — T+1、100 股、卖出印花税；`MyCsvBacktest` 默认读 **qfq**
- `aktools.AktoolsFetcher` — AKTools 拉日线 → CSV；回测只用 `loadCsv`
- `Cerebro.run` — 事件回测
- `ParallelBacktest` / `ParameterOptimizer` — 调参
- `def_strategy.smaCross` — 宏策略
- `LiveEngine.run` — 纸面实盘

## 指标约定
窗口不足 → `NaN`；EMA 输入勿含 NaN。

## 版本与发布
```scala
crquant.CrquantVersion.version // "0.1.0"
```
```bash
mill crquant.jar && ./scripts/install-local.sh
```

## 阶段文档
| 阶段 | 文档 |
|------|------|
| 0–6 | `D-0` … `D-6` |
| 7 | `D-7-phase7-design.md` |
