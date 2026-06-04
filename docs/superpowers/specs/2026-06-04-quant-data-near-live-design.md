# A 股数据层与回测贴近实盘设计

**目标**：在 crquant 内建立可审计的本地数据层 + A 股交易约束，使回测结果与实盘差距可解释、可逐步缩小。

**用户路径**：方案 C（成本、复权、日历优先）。当前 Tushare **123 积分**；部分能力需 **2000+ 分** 或东财/手工 CSV，设计分 **现阶段可做** / **积分达标后** 两档。

---

## 1. 非目标

- 毫秒/tick 级实盘行情（分钟权限另购）
- 全市场 5000+ 标的 SQLite 集群（后期）
- 自动下单、券商柜台对接（`LiveEngine` 仅纸面）

---

## 2. 架构

```text
┌─────────────┐   ┌──────────────┐   ┌─────────────────┐
│ Fetcher     │──►│ BarStore     │──►│ DataCatalog     │
│ Tushare/…   │   │ CSV 首期     │   │ manifest.json   │
└─────────────┘   └──────────────┘   └────────┬────────┘
                                                │
                     ┌──────────────────────────┼──────────────────────────┐
                     ▼                          ▼                          ▼
              DataQuality.check          TradeCalendar.align          TimeSeries
                     │                          │                          │
                     └──────────────────────────┴──────────► Cerebro + AShareBroker
```

**原则**：回测 **只读本地**；Fetcher 负责写盘 + 更新 manifest；引擎不直连 Tushare。

---

## 3. 目录与 manifest（统一路径，替换 `*_daily.csv`）

```text
data/
  manifest.json                 # 全局索引 schema_version=1
  calendar/
    sse_trade_dates.csv         # 交易日 YYYYMMDD（Tushare trade_cal 或手工）
  daily/
    qfq/{symbol}.csv            # 前复权（主回测源）
    raw/{symbol}.csv            # 非复权（对照/除权检测）
  universe/
    watchlist.txt               # 手工或导出
  meta/
    costs.json                  # 默认 A 股费率（可覆盖）
```

### manifest 条目（每条一个 symbol + adjust）

```json
{
  "symbol": "000001",
  "ts_code": "000001.SZ",
  "adjust": "qfq",
  "source": "tushare_pro_bar",
  "path": "daily/qfq/000001.csv",
  "start": "20200101",
  "end": "20260604",
  "bars": 1212,
  "vol_unit": "share",
  "fetched_at": "2026-06-04T12:00:00Z"
}
```

**规则**：

- 同一 `symbol` 不允许两条相同 `adjust`；换源先删旧条目或 bump `fetched_at` 全量重拉。
- `data/` 与 `TUSHARE_TOKEN` **不提交 git**（`.gitignore` 补充）。

---

## 4. 数据种类与积分门槛

| 数据 | 接口 | 积分 | 阶段 |
|------|------|------|------|
| 日线前复权 | `pro_bar` adj=qfq | **2000+** | 主路径（达标后） |
| 日线非复权 | `daily` | 120+ | **现状**，放 `raw/` |
| 交易日历 | `trade_cal` | 2000+ | 可先手工 `calendar/sse_trade_dates.csv` |
| 每日指标 PE/换手 | `daily_basic` | 2000+ | 可选二期 |
| 停牌/ST | `suspend_d` 等 | 2000+ | 二期过滤列表 |
| 东财前复权 | curl_cffi | 网络 | 备选，写入 `qfq/` |

**123 积分过渡期**：

1. `raw` 用 Tushare `daily`（已有）。
2. `qfq` 优先：东财 `fetch-daily-curl`（网络通时）或手工 CSV。
3. 文档与 manifest 仍标记 `adjust=qfq`，避免与 raw 混用。
4. 积分到 2000 后切换 `TushareProBarFetcher`，路径不变。

---

## 5. A 股回测约束（与 Broker 对齐）

新增 **`AShareCostConfig`**（`data/meta/costs.json` + 代码默认值）：

| 字段 | 典型值 | 说明 |
|------|--------|------|
| `commission_rate` | 0.0003 | 双边佣金 |
| `stamp_tax_rate` | 0.0005 | **仅卖出**（现行约 0.05%，可配置） |
| `lot_size` | 100 | 最小买入单位整数倍 |
| `slippage_bps` | 0 | 首期 0；可选按 bar 应用 |

**交易规则（首期实现优先级）**：

| 规则 | 行为 | 优先级 |
|------|------|--------|
| **T+1** | 当日买入的仓位 **下一交易日** 才可卖 | P0 |
| **100 股整数** | `buy/sell` 数量向下取整到 lot | P0 |
| **涨跌停** | 收盘价触及涨跌停时 **不成交**（简化：用 close 与昨收 ±10%/20% 判断） | P1 |
| **停牌** | `volume==0` 或日历标记日 **不撮合** | P1 |
| **分红除权** | 使用 **qfq** 数据；raw 仅用于校验跳空 | 数据层 |

**`AShareBroker`**：包装或替代现有 `Broker`，`Cerebro` 通过配置选择；保留 `Broker` 供测试 `commissionRate=0`。

**`Cerebro` 成交时点**（保持现有，文档写死）：

- 信号在 bar `i` 的 `onBar`；成交在 bar `i+1` **open**（已如此）。
- 等价于日线策略的「收盘算信号、次日开盘成交」，与 T+1 卖出约束并存时需文档说明边界。

---

## 6. 模块与文件（实现清单）

| 文件 | 职责 | 阶段 |
|------|------|------|
| `data/AdjustKind.scala` | Raw / Qfq / Hfq | P0 |
| `data/DataCatalog.scala` | manifest 读写、`resolve(symbol, adjust)` | P0 |
| `data/store/CsvBarStore.scala` | 统一路径 `daily/{adjust}/{symbol}.csv` | P0 |
| `data/quality/DataQuality.scala` | OHLC、排序、跳空标记 | P0 |
| `data/TradeCalendar.scala` | 加载 `calendar/*.csv`，`isTradeDate`，对齐多标的 | P0 |
| `data/AShareCostConfig.scala` | 费率加载 | P0 |
| `backtest/AShareBroker.scala` | T+1、印花税、lot | P0 |
| `backtest/Cerebro.scala` | 可选 `broker: BrokerFactory` | P0 |
| `data/tushare/TushareFetcher.scala` | 改路径 → `raw/` + 写 manifest | P0 |
| `data/tushare/TushareProBarFetcher.scala` | `pro_bar` qfq → `qfq/` | 积分后 |
| `data/tushare/TushareCalendarFetcher.scala` | `trade_cal` → calendar CSV | P1 |
| `data/tushare/RateLimiter.scala` | 50 次/分（可配置） | P0 |
| `examples/FetchTushareCsv.scala` | 拉 raw + 更新 manifest | P0 |
| `examples/FetchTushareQfq.scala` | pro_bar 或提示用东财脚本 | P1 |
| `examples/MyCsvBacktest.scala` | 经 `DataCatalog` 读 **qfq** | P0 |
| `test/.../DataCatalogSpec.scala` | 单测 manifest 往返 | P0 |
| `test/.../AShareBrokerSpec.scala` | T+1、印花税单测 | P0 |

**迁移**：`data/000001_daily.csv` → `data/daily/raw/000001.csv`；回测默认读 `qfq`（若不存在则 CLI 明确报错并提示拉取）。

---

## 7. 增量更新

```text
fetch(symbol, start, end):
  local = manifest.end
  if end <= local: skip
  else: fetch(start = local+1 day, end = today)
  merge bars by trade_date dedupe
  rewrite CSV atomically (.tmp → move)
  update manifest
```

全量重拉：删除 manifest 条目或 `--force` 标志（示例参数）。

---

## 8. 多标的加载

```scala
val cat = DataCatalog.load()
val syms = Universe.load("universe/watchlist.txt")
val feeds = cat.loadMany(syms, AdjustKind.Qfq, calendar.align = true)
ParallelBacktest.run(feeds, mkStrategy, ...)
```

`loadMany` 在 **`TradeCalendar`** 上取交集日期，避免不同股票 bar 数不一致导致并行回测错位。

---

## 9. 测试策略（集成测试单函数/file）

| 文件 | 内容 |
|------|------|
| `DataCatalogSpec` | manifest + CSV 往返 |
| `AShareBrokerSpec` | 买后同日卖被拒；卖扣印花税 |
| `DataQualitySpec` | .fixture OHLC 非法报错 |
| 不回测依赖外网 | Fetcher 可用 tag 手工测 |

---

## 10. 易错点

- **123 分无法 pro_bar**：manifest 标 `qfq` 但来源是东财/手工，须在 `source` 字段如实填写。
- **raw/qfq 混用**：`MyCsvBacktest` 默认 `AdjustKind.Qfq`，禁止静默读 raw。
- **Tushare 限频**：`RateLimiter` + 批量 sleep；日 8000 次上限。
- **成交量单位**：manifest 记 `vol_unit`；横截面比较前确认。
- **token**：仅环境变量；聊天/日志勿打印。

---

## 11. 实施顺序（任务文档用）

1. P0：`CsvBarStore` + 路径迁移 + `.gitignore`
2. P0：`DataCatalog` + `FetchTushareCsv` 写 manifest
3. P0：`TradeCalendar`（手工 CSV 先行）
4. P0：`AShareCostConfig` + `AShareBroker` + `Cerebro` 接入
5. P0：`DataQuality` + `MyCsvBacktest` 走 catalog/qfq
6. P1：涨跌停/停牌简化规则
7. P1：增量更新 + `RateLimiter`
8. 积分后：`TushareProBarFetcher`、`TushareCalendarFetcher`
9. P2：`ParallelBacktest` + `loadMany` + `Universe`

---

## 12. 验收标准

- [ ] `manifest.json` 能解析并定位 `daily/qfq/000001.csv`
- [ ] 回测使用 qfq 数据 + `AShareBroker`：卖单扣印花税，当日买入当日不可卖
- [ ] `DataQuality` 对坏 OHLC 失败且测试通过
- [ ] `TradeCalendar` 过滤非交易日（手工表即可）
- [ ] 文档说明 123 分过渡策略与 2000 分升级路径
- [ ] `data/` 不进入 git
