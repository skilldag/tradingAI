# Strategy SDK — D bulk API

## D bulk（BigQuant 对齐）

| API | 说明 |
|-----|------|
| `D.tradingDays(start, end, market)` | 区间交易日 |
| `D.instruments(start, end, market)` | bulk 标的 |
| `D.historyData(...)` | OHLCV 面板 |
| `D.features(...)` | `{field}_{0..120}` 滞后 |
| `D.factorValues(factorId, lookback, ...)` | FactorExpr 计算因子 |

## 因子

- `FactorCatalog`：`momentum` / `return` → `FactorExpr.Return(close, lookback)`
- `M.rankExpr` / `D.factorValues` / `MomentumFactor.scoreFromStore` 数值一致

## 非目标（保留设计）

- `D.financial_statements`、2000+ 预计算因子、minute bulk、多 market
