#!/usr/bin/env bash
# crquant 交互菜单 — 不用记 mill 命令
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

run_mill() {
  echo ">>> mill crquant.runMain $*"
  mill crquant.runMain "$@"
}

ensure_watchlist() {
  mkdir -p data/universe
  if [[ ! -f data/universe/watchlist.txt ]]; then
    cp scripts/template-watchlist.txt data/universe/watchlist.txt
    echo "已创建 data/universe/watchlist.txt（可编辑股票代码）"
  fi
}

pause() {
  echo
  read -r -p "按回车继续…" _
}

while true; do
  echo
  echo "========== crquant 菜单 =========="
  echo "  1) 准备股票池 (复制 template-watchlist)"
  echo "  2) 为股票池拉 qfq 数据 (东财 curl)"
  echo "  3) 智能选股排名 (StockSelectionScan)"
  echo "  4) 选股组合回测 (StockSelectionBacktest)"
  echo "  5) 单票均线回测 (MyCsvBacktest)"
  echo "  6) 拉单只股票 qfq"
  echo "  7) 打开使用说明 (docs/USAGE-zh.md)"
  echo "  8) 启动 Web 控制台 (http://127.0.0.1:8765)"
  echo "  0) 退出"
  echo "=================================="
  read -r -p "请选择 [0-8]: " choice

  case "$choice" in
    1)
      ensure_watchlist
      echo "编辑: $ROOT/data/universe/watchlist.txt"
      ;;
    2)
      ensure_watchlist
      chmod +x scripts/fetch-watchlist-qfq.sh 2>/dev/null || true
      ./scripts/fetch-watchlist-qfq.sh
      ;;
    3)
      ensure_watchlist
      read -r -p "Top K [默认 5]: " k
      k="${k:-5}"
      read -r -p "日期 YYYYMMDD [默认最新]: " d
      if [[ -n "$d" ]]; then run_mill examples.StockSelectionScan "$k" "$d"
      else run_mill examples.StockSelectionScan "$k"
      fi
      ;;
    4)
      ensure_watchlist
      read -r -p "Top K [默认 5]: " k
      k="${k:-5}"
      run_mill examples.StockSelectionBacktest "$k"
      ;;
    5)
      read -r -p "股票代码 [默认 000001]: " sym
      sym="${sym:-000001}"
      run_mill examples.MyCsvBacktest "$sym"
      ;;
    6)
      read -r -p "股票代码: " sym
      [[ -z "$sym" ]] && echo "已取消" && continue
      read -r -p "开始 YYYYMMDD [20200101]: " start
      start="${start:-20200101}"
      read -r -p "结束 YYYYMMDD [今天]: " end
      end="${end:-$(date +%Y%m%d)}"
      ./scripts/fetch-daily-curl.sh "$sym" "$start" "$end"
      ;;
    7)
      if command -v open >/dev/null 2>&1; then open "$ROOT/docs/USAGE-zh.md"
      elif command -v xdg-open >/dev/null 2>&1; then xdg-open "$ROOT/docs/USAGE-zh.md"
      else echo "请阅读: $ROOT/docs/USAGE-zh.md"
      fi
      ;;
    8)
      echo "启动后浏览器打开 http://127.0.0.1:8765/ （Ctrl+C 停止）"
      exec "$ROOT/scripts/crquant-ui.sh"
      ;;
    0)
      echo "再见。"
      exit 0
      ;;
    *)
      echo "无效选项"
      ;;
  esac
  pause
done
