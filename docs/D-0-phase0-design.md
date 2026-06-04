# Phase 0：Scala 3 + Mill 环境热身

## 技术栈
| 项 | 选择 |
|---|---|
| 语言 | Scala 3.8.3 |
| 构建 | Mill 1.1.2 |
| 数值 | breeze（DenseVector，对标 num.cr） |

## 目录
```
build.mill
crquant/src/crquant/metrics/   # 核心指标
crquant/src/examples/          # HelloQuant 入口
crquant/test/src/              # munit 集成测试
```

## 命令
```bash
mill crquant.compile
mill crquant.run
mill crquant.test
```

## 指标（易错点）
- 年化收益：日均对数收益 × 252（线性近似）
- 夏普：超额日收益 mean/std × √252，样本方差 n-1
- 最大回撤：价格相对历史峰值的 `(peak - price) / peak` 最大值

## 路线图映射（Crystal → Scala）
| 阶段 | Scala 对应 |
|---|---|
| 0 | 本阶段：Mill + breeze 指标 |
| 1 | `Bar` / `TimeSeries` / CSV-Parquet loader |
| 2 | `Indicator` + breeze 向量化 |
| 3 | 事件驱动回测（Broker / Strategy / Cerebro） |
| 4 | `scala.concurrent` / Loom 虚拟线程并行参数扫描 |
| 5 | 宏 DSL（inline + quotes） |
| 6 | WebSocket 行情 + 券商 API |
| 7 | munit 回归 + 发布 Maven |
