# crquant 使用说明（无 UI 版）

当前 crquant 是 **命令行工具**，没有图形界面。下面按「你想做什么」选路径。

## 一张总览

```mermaid
flowchart TD
  A[开始] --> B{有 data/daily/qfq 吗?}
  B -->|没有| C[准备数据]
  B -->|有| D{想做什么?}
  C --> C1[cp template-watchlist]
  C --> C2[fetch-watchlist-qfq.sh]
  D --> E[单只股票择时回测]
  D --> F[智能选股排名]
  D --> G[选股组合回测]
  E --> E1[MyCsvBacktest 代码]
  F --> F1[StockSelectionScan topK]
  G --> G1[StockSelectionBacktest topK]
```

## 第一次使用（推荐顺序）

```bash
cd /path/to/crquant

# 0. 本地 Web 界面（推荐）
./scripts/crquant-ui.sh
# 浏览器打开 http://127.0.0.1:8765/

# 或终端菜单
./scripts/crquant-menu.sh

# 1. 股票池
mkdir -p data/universe
cp scripts/template-watchlist.txt data/universe/watchlist.txt

# 2. 拉前复权日线（需网络 / curl_cffi）
./scripts/fetch-watchlist-qfq.sh

# 3. 智能选股：看谁排前面
mill crquant.runMain examples.StockSelectionScan 5

# 4. 组合回测：历史上这样换仓赚不赚钱
mill crquant.runMain examples.StockSelectionBacktest 5

# 5. 单票均线策略（和选股无关，对比用）
mill crquant.runMain examples.MyCsvBacktest 000001
```

## 命令速查

| 你想… | 命令 | 输出在哪 |
|--------|------|----------|
| 拉 Tushare 非复权 | `./scripts/fetch-tushare.sh 000001` | `data/daily/raw/` |
| 拉东财前复权 | `./scripts/fetch-daily-curl.sh 000001` | `data/daily/qfq/` |
| 拉整池 qfq | `./scripts/fetch-watchlist-qfq.sh` | 每只 `data/daily/qfq/{代码}.csv` |
| **选股排名** | `mill crquant.runMain examples.StockSelectionScan 5` | `data/universe/selection_*.csv` |
| **选股回测** | `mill crquant.runMain examples.StockSelectionBacktest 5` | 终端统计 |
| 单票均线回测 | `mill crquant.runMain examples.MyCsvBacktest 000001` | 终端统计 |
| 跑测试 | `mill crquant.test` | — |

`StockSelectionScan` 参数：`topK [YYYYMMDD]`，例如 `5 20241231`。

## 要不要 UI？

| 方式 | 优点 | 现状 |
|------|------|------|
| **Web 控制台** `crquant-ui.sh`（Scala） | 看池子、选股表、点按钮跑任务 | 已提供 |
| **终端菜单** `crquant-menu.sh` | 不用记命令 | 已提供 |
| **README + 本文** | 完整、可搜索 | 已提供 |
| **本地网页**（看池子、点按钮跑扫描） | 最直观 | **未做**，可二期 |
| **券商/聚宽** | 真下单 | 不在 crquant 内 |

个人量化常见路径：**先 CLI 验证策略 → 再考虑简单网页**。全功能 UI 投入大，且你当前瓶颈多在 **数据拉取**，不在点按钮。

## 常见问题

**Q: 报错缺少 qfq？**  
A: 先对那只股票跑 `./scripts/fetch-daily-curl.sh 代码`，或整池 `./scripts/fetch-watchlist-qfq.sh`。

**Q: Scan 和 Backtest 区别？**  
A: Scan = 某一天谁该买（研究清单）；Backtest = 过去按月换仓赚不赚钱。

**Q: 和 MyCsvBacktest 关系？**  
A: 选股决定 **买哪几只**；MyCsvBacktest 决定 **一只里何时买卖**（均线）。可只用其一，也可以后组合。

## 设计文档

- 数据层：[superpowers/specs/2026-06-04-quant-data-near-live-design.md](superpowers/specs/2026-06-04-quant-data-near-live-design.md)
- 选股：[superpowers/specs/2026-06-05-stock-selection-design.md](superpowers/specs/2026-06-05-stock-selection-design.md)
