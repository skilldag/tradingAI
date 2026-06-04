# Phase 1：行情与存储

## 目标
统一 K 线结构，CSV 读写，多频率对齐。

## 核心类型
| 类型 | 职责 |
|------|------|
| `Bar` | OHLCV + `Instant` |
| `Tick` | 逐笔价量 |
| `OrderBook` | 买卖档位快照 |
| `TimeSeries` | 有序 `Vector[Bar]`，查询/重采样/对齐 |
| `DataLoader` | CSV 读写（Parquet TODO） |

## 易错点
- `TimeSeries` 构造要求 bar 按 `time` 升序
- `align`：对每个目标时刻取 `time <= target` 的最后一条（前向填充）
- `resample`：按 UTC 秒截断桶边界聚合 OHLCV
- CSV 时间列为 ISO-8601 秒精度

## 产出命令
```bash
mill crquant.runMain examples.LoadBars
mill crquant.test
```

## 下一步（Phase 2）
`Indicator`：SMA/EMA/RSI 等，输入 `TimeSeries.close`。
