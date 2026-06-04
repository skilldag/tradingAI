# 量化交易数据设计（A 股 · 对齐 crquant）

**智能选股**：[docs/superpowers/specs/2026-06-05-stock-selection-design.md](superpowers/specs/2026-06-05-stock-selection-design.md)（`crquant.selection`、watchlist、动量 topK）

## 1. 要哪些数据（按阶段）

| 阶段 | 必需 | 可选 | 用途 |
|------|------|------|------|
| **研究 / 回测** | 日线 OHLCV（建议前复权） | 指数、行业、ST 列表 | `Cerebro`、指标、调参 |
| **策略增强** | 标的池（成分股、流动性过滤） | 财报、估值 `daily_basic` | 选股、多标的并行回测 |
| **更接近实盘** | 佣金、印花税、滑点参数 | 分钟线、停牌日历 | `Broker` 成本、成交约束 |
| **实盘 / 模拟** | 实时或延迟行情 | 委托回报、持仓 | `LiveEngine`、风控 |

**123 积分 Tushare 现实**：先用 **`daily` 非复权**；前复权需 `pro_bar`（2000+ 分）或东财 `qfq`（网络通时）。

---

## 2. 存储策略（三档，与现架构兼容）

```text
拉数(Fetcher) → 本地缓存 → DataLoader.loadCsv → TimeSeries → 引擎
```

### 档 A：CSV 目录（当前，建议继续）

适合：单用户、标的 < 500、日线为主。

```text
data/
  manifest.json              # 元数据索引（待建）
  daily/
    qfq/                     # 前复权（有则放这里）
      000001.csv
    raw/                     # 非复权（Tushare daily）
      000001.csv
  universe/
    hs300_20241231.txt       # 标的列表
```

**文件格式**（与现有一致）：

```text
time,open,high,low,close,volume
2020-01-02T00:00:00Z,14.18,14.48,14.08,14.4,1530232.0
```

**命名**：`{六位代码}.csv`，代码在 `manifest` 里映射 `ts_code`、名称、交易所。

### 档 B：manifest + Fetcher 元数据（下一步推荐）

不换存储介质，只加 **索引层**，避免「只有 OHLCV、不知道复权类型」。

```json
{
  "symbol": "000001",
  "ts_code": "000001.SZ",
  "name": "平安银行",
  "adjust": "raw",
  "source": "tushare",
  "start": "20200101",
  "end": "20260604",
  "path": "daily/raw/000001.csv",
  "bars": 1212,
  "fetched_at": "2026-06-04T12:00:00Z"
}
```

### 档 C：SQLite / Parquet（标的上千、分钟线再上）

| 格式 | 何时 |
|------|------|
| **Parquet** | 多标的、列式分析、备份 |
| **SQLite** | 按日期/标的查询、增量更新一条记录 |

crquant 仍通过 **适配器** 读出 `TimeSeries`，回测代码不变。

---

## 3. 逻辑模型（与代码对应）

```text
Bar(time, o,h,l,c,v)
  ↑
TimeSeries(symbol, bars[])     # 单标的、有序
  ↑
Universe(symbols[])            # 标的池（待建）
  ↑
DataCatalog                    # manifest 读写（待建）
```

---

## 4. 建议新增模块（文件列表）

| 文件 | 职责 |
|------|------|
| `data/DataCatalog.scala` | 读/写 `manifest.json`，解析路径 |
| `data/AdjustKind.scala` | `Raw` / `Qfq` / `Hfq` 枚举 |
| `data/Universe.scala` | 标的列表加载 |
| `data/tushare/TushareFetcher.scala` | ✅ 已有，`daily` → CSV |
| `data/tushare/TushareProBarFetcher.scala` | TODO：`pro_bar` 前复权（2000+ 分） |
| `data/quality/DataQuality.scala` | 缺 bar、OHLC 合法性、除权跳空标记 |
| `examples/FetchUniverse.scala` | 批量拉指数成分 → 多 CSV |

**存储相关（可选后期）**：

| 文件 | 职责 |
|------|------|
| `data/store/CsvBarStore.scala` | 统一读写路径规则 |
| `data/store/SqliteBarStore.scala` | TODO |

---

## 5. 拉数 / 更新流程

```mermaid
flowchart LR
  Tushare[Tushare Fetcher]
  CSV[data/daily/raw/*.csv]
  Manifest[manifest.json]
  Load[DataLoader.loadCsv]
  BT[Cerebro / 调参]

  Tushare --> CSV
  Tushare --> Manifest
  CSV --> Load
  Manifest --> Load
  Load --> BT
```

**规则**：

1. **回测只读本地**，不在线调 API（避免 8000 次/日上限）。
2. **增量更新**：`end_date = 今天`，与本地 manifest 的 `end` 比对，只补缺失区间（TODO）。
3. **失败不覆盖**：与 `AktoolsFetcher` 相同，先写 `.tmp` 再 `move`。

---

## 6. 数据质量检查（集成测试一条即可）

| 检查 | 说明 |
|------|------|
| `bars` 非空、按 `time` 升序 | `TimeSeries` 已 require |
| `low ≤ open,close ≤ high` | 逐 bar 校验 |
| 交易日缺口 | 对比 `trade_cal`（2000+ 分）或允许节假日空洞仅打 log |
| 复权类型一致 | manifest `adjust` 与回测配置一致 |

---

## 7. 与你当前资源的对照

| 能力 | 123 积分 | 建议 |
|------|----------|------|
| 日线非复权 | ✅ `daily` | 主数据，`daily/raw/` |
| 日线前复权 | ❌ | 积分到 2000 用 `pro_bar`，或东财 curl |
| 分钟 / 实时 | ❌ 另付费 | 现阶段不做 |
| 存储 | 本地 CSV | 加 `manifest` 即可 |

---

## 8. 样例：批量拉沪深300成分（伪代码）

```bash
export TUSHARE_TOKEN='...'
# 1. 获取成分列表（需 2000+ index_weight；或手工 universe/hs300.txt）
# 2. 循环
for s in 000001 600519 ...; do
  ./scripts/fetch-tushare.sh "$s" 20200101 20260604
done
# 3. 回测
mill crquant.runMain examples.MyCsvBacktest 000001
```

```scala
// 目标用法（DataCatalog 建成后）
val cat   = DataCatalog.load(Paths.get("data/manifest.json"))
val path  = cat.resolve("000001", AdjustKind.Raw)
val data  = DataLoader.loadCsv("000001", path)
val res   = Cerebro.run(data, SmaCross(5, 20, 100))
```

---

## 9. 易错点

- **复权混用**：同一策略不要混 raw 与 qfq CSV。
- **成交量单位**：Tushare `vol` 与东财可能不一致，横截面比较时注意。
- **Tushare 限频**：批量拉数加 `sleep`，每分钟 < 50 次。
- **token**：只放 `TUSHARE_TOKEN` 环境变量，不进 git。

---

## 10. 实施顺序（任务）

1. [ ] 目录 `data/daily/raw/` + 迁移现有 `*_daily.csv`
2. [ ] `DataCatalog` + `manifest.json` 写入（`FetchTushareCsv` 成功后更新）
3. [ ] `DataQuality.check(series)` + 单测
4. [ ] `FetchUniverse` 批量脚本（带 sleep）
5. [ ] （积分 2000+）`TushareProBarFetcher` → `daily/qfq/`
6. [ ] （可选）SQLite 存储适配器
