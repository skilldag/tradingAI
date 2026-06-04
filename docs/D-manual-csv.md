# 手工 CSV（东财 API 不可用时）

## 文件路径与列

- 路径：`data/{代码}_daily.csv`，例如 `data/000001_daily.csv`
- 表头（必须一致）：

```text
time,open,high,low,close,volume
2020-01-02T00:00:00Z,14.18,14.48,14.08,14.4,1530232.0
```

- `time`：交易日，ISO-8601  UTC 零点，如 `2020-01-02T00:00:00Z`
- 价格：与导出工具一致（前复权建议用于长期回测）

## 从同花顺 / 东方财富客户端导出

1. 打开个股日线，导出 Excel/CSV
2. 在表格中保留：日期、开盘、最高、最低、收盘、成交量
3. 用 Excel/脚本把日期列改成 `yyyy-MM-ddT00:00:00Z`
4. 列顺序调整为 `time,open,high,low,close,volume`（注意导出列名可能是 开盘/最高/最低/收盘）

## 回测

```bash
mill crquant.runMain examples.MyCsvBacktest 000001
```

`MyCsvBacktest` 第一参数须与文件名中的代码一致。
