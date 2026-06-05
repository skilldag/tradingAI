# crquant 使用说明

产品入口：`make run` → http://127.0.0.1:8765/  
终端菜单：`./scripts/crquant-menu.sh`

## 第一次使用

```bash
cd /path/to/crquant

# 1. 股票池
mkdir -p data/universe
cp scripts/template-watchlist.txt data/universe/watchlist.txt

# 2. 确认 Qlib 可读（无需导入 CSV）
export QLIB_DATA_ROOT=~/Downloads/qlib_bin   # 可选
make run → /data 查看 watchlist 覆盖
# 或 UC1「检查 Qlib 覆盖」

# 3. 选股 / 回测
mill crquant.runMain examples.StockSelectionScan 5
mill crquant.runMain examples.StockSelectionBacktest 5
mill crquant.runMain examples.MyCsvBacktest 000001
```

## 命令速查

| 你想… | 命令 | 输出 |
|--------|------|------|
| Qlib 覆盖检查 | `make run` → `/data` 或 UC1 | watchlist vs bin |
| 选股排名 | `mill crquant.runMain examples.StockSelectionScan 5` | `data/universe/selection_*.csv` |
| 选股回测 | `mill crquant.runMain examples.StockSelectionBacktest 5` | 终端统计 |
| 单票回测 | `mill crquant.runMain examples.MyCsvBacktest 000001` | 终端统计 |
| 测试 | `mill crquant.test` | — |
