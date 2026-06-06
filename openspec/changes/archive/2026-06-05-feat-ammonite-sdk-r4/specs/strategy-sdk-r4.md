# Spec: strategy-sdk R4

## R4-a: 分钟 K 线

| API | 行为 |
|-----|------|
| `Frequency.Minute` | `BarData.history(sym, field, count, Frequency.Minute)` |
| 数据源 | `data/minute/{symbol}.csv`（可选）；无文件则返回空 Vector |
| `current()` | 仍用日 K（回测主循环为日线） |

**易错**：分钟 history 按 **当前交易日** 过滤；无 minute feed 时不抛错，返回空。

## R4-b: scriptHash 提示

| 字段 | 说明 |
|------|------|
| `GET /api/strategies/{id}` | 增加 `sourceStale: bool`、`defaultRunScriptHash` |
| UI | 源码 Tab 显示黄色提示：绩效基于旧版本脚本 |

## 文件

| 文件 | 改动 |
|------|------|
| `SdkTypes.scala` | `Frequency.Minute` |
| `MinuteBarStore.scala` | 加载 `data/minute/*.csv` |
| `PortfolioBarData.scala` | minute history |
| `PortfolioBacktestLoop.scala` | 传入 minuteFeeds |
| `StrategyBackend.scala` | sourceStale |
| `strategy.html` | 警告 + .sc 文案 |
| `StrategySdkR4Integration.scala` | 集成测 |
