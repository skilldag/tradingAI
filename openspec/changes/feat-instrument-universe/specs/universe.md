# Spec Delta: 股票池来源

## 新增

### PoolSource

- `Watchlist(path)`：每行六位代码，兼容现有 `watchlist.txt`
- `Instrument(index)`：读 `{qlibRoot}/instruments/{index}.txt`，按 asOf 过滤成分

### InstrumentIndex

- 输入：qlibRoot、index 名（如 `csi300`）
- 输出：六位 A 股代码列表（`QlibSymbols.fromQlibCode`）
- 过滤：`start ≤ asOf ≤ end`（LocalDate，闭区间）
- 去重：同一 asOf 下同一 symbol 只保留一次

### UC2 Scan

- 请求体可选 `pool`：`watchlist`（默认）或 `csi300` 等
- Instrument 池扫描时 universe 大小由指数成分决定，不再限于 watchlist 行数
