# Proposal: Qlib instruments 动态成分池

## 为什么

- `instruments/*.txt` 已在 `/data` dashboard 扫描展示，但 **选股/回测仍只读** `watchlist.txt`
- 指数研究需要 **时点正确（PIT）** 成分：2018 回测不能用「现在的沪深300」
- 手工维护 300 只代码不可行

## 决策

新增 `InstrumentIndex` + `PoolSource`：

```text
watchlist.txt          → PoolSource.Watchlist
instruments/csi300.txt → PoolSource.Instrument("csi300") + asOf
```

- 默认行为不变：`pool=watchlist`
- UC2 / CLI / Scan pending 可选 `pool=csi300|csi500|…`
- `asOf` 对 Instrument 池：**过滤** `start ≤ asOf ≤ end`；空则用 Qlib 日历最后交易日

## 范围

- `InstrumentIndex` 解析与 `membersAt`
- `Universe.load(PoolSource, …)`、`SelectionRunner.run(PoolSource, …)`
- `QuantActions.runScan`、UI UC2 下拉、CLI 第三参数
- 集成测试（assume 本地 qlib_bin）

## 非范围

- 组合回测 `StockSelectionBacktest` 改指数池（仍用 watchlist）
- instruments 写入 / 在线更新
- 财务、行业、停牌
