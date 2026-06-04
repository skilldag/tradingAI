# AKTools 数据接入设计（方案 B：拉取 + 缓存 CSV）

## 目标
用 AKTools HTTP 拉 A 股（等）日线，**写入 `data/*.csv`**；回测、调参、指标**只通过 `DataLoader.loadCsv`**，不依赖运行时 AKTools 在线。

## 非目标
- 回测时直连 HTTP
- akshare4j / 全接口封装
- Maven Central 发布变更

## 架构

```text
python -m aktools (:8080)
        │
        ▼ HTTP GET /api/public/stock_zh_a_hist?...
┌───────────────────┐
│ AktoolsFetcher    │  crquant.data 包
│  → AktoolsParser  │
│  → writeCsv       │
└─────────┬─────────┘
          ▼
   data/{symbol}_daily.csv   ← 唯一回测数据源
          ▼
   DataLoader.loadCsv → TimeSeries → Cerebro
```

## 模块

| 类/对象 | 职责 |
|---------|------|
| `AktoolsConfig` | `baseUrl` 默认 `http://127.0.0.1:8080`，`timeout` |
| `AktoolsClient` | 拼 query、`HttpClient` GET、返回 body 字符串 |
| `AktoolsParser` | JSON → `Vector[Bar]`（兼容中文/英文字段名） |
| `AktoolsFetcher` | `fetchDaily(...): TimeSeries` + **必写 CSV** |
| `DataLoader` | 不变，继续 `loadCsv` / `writeCsv` |

## API（对外）

```scala
object AktoolsFetcher:
  def fetchDaily(
      symbol: String,           // 如 "000001"
      startDate: String,        // "20200101"
      endDate: String,
      adjust: String = "qfq",  // "", "qfq", "hfq"
      cachePath: Option[Path] = None  // 默认 data/{symbol}_daily.csv
  ): TimeSeries
```

流程：
1. 请求 AKTools
2. 解析为 `TimeSeries`
3. `DataLoader.writeCsv(path, series)`
4. 返回 `series`（调用方可选择再 `loadCsv` 校验）

## CSV 路径约定

- 默认：`data/{symbol}_daily.csv`（与 `DataLoader.defaultDataDir` 一致）
- 示例：`data/000001_daily.csv`、`data/510300_daily.csv`

## AKTools 请求

```text
GET {baseUrl}/api/public/stock_zh_a_hist
  ?symbol={symbol}
  &period=daily
  &start_date={yyyyMMdd}
  &end_date={yyyyMMdd}
  &adjust={adjust}
```

## JSON 解析（易错点）

akshare 返回列名常为中文，解析时同时支持：

| 中文 | 英文 |
|------|------|
| 日期 | date |
| 开盘 | open |
| 收盘 | close |
| 最高 | high |
| 最低 | low |
| 成交量 | volume |

- 日期：支持 `yyyy-MM-dd`、`yyyyMMdd` → `Instant`（日线用 `T00:00:00Z`）
- 按时间升序排序后再写 CSV

## 错误处理

| 情况 | 行为 |
|------|------|
| 连接拒绝 / 超时 | `AktoolsException("请先运行: python -m aktools")` |
| HTTP 非 2xx | 带 status 与 body 摘要 |
| 空数组 | `AktoolsException("no bars returned")` |
| 缺字段 | 指出缺失列名 |

**不写半成品 CSV**：失败时不覆盖已有 cache 文件。

## 示例入口

`examples.FetchDailyCsv.scala`：

```bash
# 终端 1
pip install akshare aktools
python -m aktools

# 终端 2
mill crquant.runMain examples.FetchDailyCsv
# 输出：写入 data/000001_daily.csv，bars=N

mill crquant.runMain examples.MyCsvBacktest  # 仅 loadCsv 回测
```

## 测试

| 测试 | 方式 |
|------|------|
| `AktoolsParserSpec` | 内嵌 JSON 样例，无外网 |
| `AktoolsFetcherSpec` | 可选：`AKTOOLS_URL` 存在时集成拉取；默认 CI 只跑 Parser |
| `RegressionSpec` | 不改；仍用 SampleData/CSV |

## 依赖

- **不新增** Maven 依赖（`java.net.http` + 手写 JSON 解析，或仅用 `scala.util.parsing.json` / 简单 split）
- 若 JSON 复杂，可增 `mvn"com.lihaoyi::upickle:4.x"`（实现时再定，优先零依赖）

## 运维说明（README 片段）

1. 安装：`pip install akshare aktools`
2. 启动：`python -m aktools --host 127.0.0.1 --port 8080`
3. 拉数：`mill crquant.runMain examples.FetchDailyCsv`
4. 回测：只读 `data/*.csv`

## 验收标准

- [ ] `FetchDailyCsv` 在 AKTools 运行时生成合法 CSV
- [ ] `DataLoader.loadCsv` 读回与写入 bar 数一致
- [ ] `Cerebro.run` 使用 loadCsv 数据可跑通
- [ ] AKTools 未启动时 fetch 失败且错误信息明确
- [ ] `AktoolsParserSpec` 不依赖外网通过
