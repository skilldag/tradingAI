# crquant 系统规范（当前真值）

## 模块
| 包 | 职责 |
|----|------|
| `crquant.data` | Bar/TimeSeries/DataHub/FactorExpr |
| `crquant.data.qlib` | Qlib bin 读取与元数据扫描 |
| `crquant.data.provider` | QlibFieldStore / CalendarIndex |
| `crquant.selection` | 横截面选股 |
| `crquant.backtest` | Broker/Cerebro/Strategy |
| `crquant.ui` | LocalUiServer + UC0–UC4 + 研究页 |
| `crquant.research` | ResearchStore · run/curve JSON |
| `crquant.sdk` | 策略 SDK（`.sc` 脚本 · M/D/T Facade · 回测/Live 循环） |
| `crquant.script` | `StrategySourceStore` + `UserStrategyStore` — 内置/用户 `.sc` |

## 数据路径（唯一产品源）

```text
QLIB_DATA_ROOT (默认 ~/Downloads/qlib_bin)
  → DataHub.bars / loadMany / evalCross
  → 选股/回测
```

配置：`data/config.json`（可选）、`data/universe/watchlist.txt`、`data/research/**`（研究 run/曲线/笔记，UC3 回测自动写入）、`data/strategies/user-index.json` + `{id}.sc`（用户自建策略）

**策略源码**：仅 `.sc` + `import crquant.sdk._`。内置模板见 `resources/strategies/*.sc`；新建用户策略 seed 为 `_starter.sc`。

股票池来源（UC2 选股）：
- `watchlist`：手工列表（默认）
- `instruments/{index}.txt`：如 `csi300`，按 `asOf` 过滤指数成分（PIT）

API：`GET /api/data/dashboard` · `GET /api/research/runs` · `GET/PATCH/DELETE /api/research/runs/{id}` · `GET .../curve` · `POST /api/strategies` · `GET /api/strategies/sdk-api`

UI：`/strategies` — 策略目录（内置 + 用户，可创建）· `/strategy?id=` — 详情与源码 · `/research` — 研究历史

## 依赖
Scala 3.8.3, Mill 1.1.2, breeze 2.1.0

## 版本
`io.crquant::crquant:0.1.0`
