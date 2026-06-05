# crquant

Scala 3 + Mill 量化库：行情、指标、回测、并行调参、宏 DSL、模拟实盘。

**版本** `0.1.0` · **坐标** `io.crquant::crquant:0.1.0`

## 快速开始

**产品入口（推荐）**：`make run` → http://127.0.0.1:8765/（UC0–UC4 + Plan + 聊天；写盘需点「确认」）  
Agent 源码在仓库内 `cragent/`；配置 `CR_AGENT_API_KEY`。多步执行：`mill cragentCli.run`（plan/graph）。  
或终端菜单：`./scripts/crquant-menu.sh`  
说明：[docs/USAGE-zh.md](docs/USAGE-zh.md) · **用例**：[docs/UI-USE-CASES-zh.md](docs/UI-USE-CASES-zh.md) · **Agent**：[docs/CR-AGENT-INTEGRATION-zh.md](docs/CR-AGENT-INTEGRATION-zh.md)

```bash
mill crquant.compile
mill crquant.test
mill crquant.run                    # HelloQuant
mill crquant.runMain examples.BacktestDemo
```

## A 股日线（Qlib 直读）

回测/选股 **直读** 本地 Qlib bin，无需 CSV 导入。

```bash
# 默认 ~/Downloads/qlib_bin，或 export QLIB_DATA_ROOT=...
mill crquant.runMain examples.MyCsvBacktest 000001       # T+1 / 印花税 / 100 股
# Web：make run → /data 查看 watchlist 覆盖
```

## 智能选股（横截面动量）

设计说明：[docs/superpowers/specs/2026-06-05-stock-selection-design.md](docs/superpowers/specs/2026-06-05-stock-selection-design.md)

```bash
cp scripts/template-watchlist.txt data/universe/watchlist.txt
mill crquant.runMain examples.StockSelectionScan 5
mill crquant.runMain examples.StockSelectionBacktest 5
```

## 作为依赖（本地）

```bash
mill crquant.jar
./scripts/install-local.sh
```

```scala
// build.mill / build.sbt
mvn"io.crquant::crquant:0.1.0"
```

```scala
import crquant.backtest.*
import crquant.backtest.strategies.SmaCross
import crquant.data.SampleData

val data = SampleData.dailyBars("AAPL", java.time.Instant.parse("2020-01-02T00:00:00Z"), 252)
val res  = Cerebro.run(data, SmaCross(5, 20, 100))
println(res.stats.sharpeRatio)
```

## 模块

| 包 | 能力 |
|----|------|
| `data` | Bar、TimeSeries、CSV、`aktools` 拉数缓存 |
| `metrics` | 夏普、回撤 |
| `indicators` | SMA、RSI、MACD… |
| `backtest` | Cerebro、Broker |
| `optimize` | 并行、网格搜索 |
| `dsl` | `def_strategy` |
| `live` | tick、风控 |

详见 [docs/D-crquant-current.md](docs/D-crquant-current.md)、[docs/examples.md](docs/examples.md)。

## 路线图

| 阶段 | 状态 |
|------|------|
| 0–6 | ✅ 指标 / 数据 / 回测 / 并行 / DSL / 模拟实盘 |
| 7 | ✅ 回归测试、文档、本地安装脚本 |

## 开发

```bash
mill crquant.test
mill crquant.runMain examples.BenchmarkDemo
mill crquant.jar && ./scripts/install-local.sh
```

文档索引：[docs/README.md](docs/README.md) · OpenSpec：[openspec/specs/crquant.md](openspec/specs/crquant.md)

## 依赖

- [breeze](https://github.com/scalanlp/breeze) 2.1.0
- [munit](https://scalameta.org/munit/)（仅测试）
