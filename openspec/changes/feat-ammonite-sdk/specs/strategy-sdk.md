# Spec: strategy-sdk (R1)

## 脚本

- 格式：`.sc`（Scala + `crquant.sdk`）
- 加载：`ScalaScriptSession`（dotty 编译 → `Strategy$` ClassLoader）
- 约定：`object Strategy extends StrategyLifecycle` 或顶层 lifecycle def（自动包装）
- 存储：`StrategySourceStore` 优先 `data/strategies/{id}.sc`，fallback `.crq`

## SDK（`crquant.sdk`）

| API | R1 |
|-----|-----|
| `StrategyLifecycle` | initialize / beforeTrading / handleBar / afterTrading |
| `StrategyContext.params` | pool, topK, lookback, rebalance |
| `calendar.*` | tradingDay, isRebalanceDay, prev/next |
| `BarData` | current, history, currentTime |
| `account.*` | cash, totalValue, positions（只读） |
| `trade.rebalanceEqualWeight` | 下一开盘等权调仓 |
| `selection.rank(FactorId.Momentum, lookback)` | 横截面 rank |

## 执行

`StrategyRunner` → `.sc` 走 `StrategySdkRunner` → `PortfolioBacktestLoop` → `ResearchStore.scriptHash`

## Agent

`crquant_script_api` → `SdkRegistry.apiDocJson`
