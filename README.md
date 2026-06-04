# crquant

Scala 3 + Mill 量化库：行情、指标、回测、并行调参、宏 DSL、模拟实盘。

**版本** `0.1.0` · **坐标** `io.crquant::crquant:0.1.0`

## 快速开始

**产品入口（推荐）**：`make run` 或 `./scripts/crquant-ui.sh` → http://127.0.0.1:8765/（UC0–UC4 + Plan + 聊天；写盘需点「确认」）  
Agent 源码在仓库内 `cragent/`；配置 `CR_AGENT_API_KEY`。多步执行：`mill cragentCli.run`（plan/graph）。  
或终端菜单：`./scripts/crquant-menu.sh`  
说明：[docs/USAGE-zh.md](docs/USAGE-zh.md) · **用例**：[docs/UI-USE-CASES-zh.md](docs/UI-USE-CASES-zh.md) · **Agent**：[docs/CR-AGENT-INTEGRATION-zh.md](docs/CR-AGENT-INTEGRATION-zh.md)

```bash
mill crquant.compile
mill crquant.test
mill crquant.run                    # HelloQuant
mill crquant.runMain examples.BacktestDemo
```

## A 股日线（贴近实盘目录）

回测默认读 **前复权**：`data/daily/qfq/{代码}.csv`；非复权在 `data/daily/raw/`。索引见 `data/manifest.json`。

```bash
# 旧版 data/*_daily.csv 迁移
./scripts/migrate-data-layout.sh
```

### 非复权 raw（Tushare 123 积分）

```bash
export TUSHARE_TOKEN='你的token'   # 勿提交到 git
./scripts/fetch-tushare.sh 000001 20200101 20260604
```

### 前复权 qfq（回测必需）

```bash
./scripts/fetch-daily-curl.sh 000001 20200101 20260604   # → data/daily/qfq/000001.csv
# 或 Tushare 2000+ 积分: mill crquant.runMain examples.FetchTushareQfq 000001
mill crquant.runMain examples.MyCsvBacktest 000001       # T+1 / 印花税 / 100 股
```

## 智能选股（横截面动量）

设计说明：[docs/superpowers/specs/2026-06-05-stock-selection-design.md](docs/superpowers/specs/2026-06-05-stock-selection-design.md)

```bash
cp scripts/template-watchlist.txt data/universe/watchlist.txt
chmod +x scripts/fetch-watchlist-qfq.sh
./scripts/fetch-watchlist-qfq.sh              # 为池内每只拉 qfq（或逐只 fetch-daily-curl.sh）
mill crquant.runMain examples.StockSelectionScan 5           # Top5 排名 → data/universe/selection_*.csv
mill crquant.runMain examples.StockSelectionBacktest 5       # 月度调仓组合回测
```

**浏览器能开、系统 curl 52**：`pip install -r scripts/requirements-fetch.txt` 后 `python scripts/test_curl_cffi_once.py`（会打印每种指纹的失败原因）。成功再 `./scripts/fetch-daily-curl.sh`。仍失败见 [docs/D-manual-csv.md](docs/D-manual-csv.md) 手工 CSV。

`curl (52)`：东财限流/网络波动 → 稍后重试、换热点，或 `EM_CHUNK_DAYS=60 ./scripts/fetch-daily-curl.sh ...`。

Mac 上常见：**curl 东财成功、akshare/requests 失败**（与 Python 3.12/3.14 无关）→ **不要用 AKTools**，用上面 `fetch-daily-curl.sh`。

## AKTools（可选，requests 正常时）

```bash
./scripts/start-aktools.sh
mill crquant.runMain examples.FetchDailyCsv
```

AKTools 未启动时 `FetchDailyCsv` 会提示：`请先运行: python -m aktools`。拉取失败不会覆盖已有 CSV。

**东财 HTTP 500 / `ConnectionError` / `curl (52) Empty reply`**：先 `./scripts/test-eastmoney.sh`。若 **curl 东财 200 但 akshare 失败**（Mac 上常见），用 **curl 拉数脚本**（不经过 AKTools/requests）：

```bash
./scripts/fetch-daily-curl.sh 000001
mill crquant.runMain examples.MyCsvBacktest 000001
```

已有 `data/*.csv` 时可直接 `MyCsvBacktest`，不必开 AKTools。

`No supported WebSocket library` 仅为 uvicorn 提示，**不影响** HTTP 拉日线；可选：`pip install 'uvicorn[standard]'`。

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
