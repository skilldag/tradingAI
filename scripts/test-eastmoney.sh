#!/usr/bin/env bash
# 诊断：本机能否直连东财（akshare 底层）。与 crquant 无关。
set -euo pipefail
cd "$(dirname "$0")/.."
unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy
export NO_PROXY='*'

URL='https://push2his.eastmoney.com/api/qt/stock/kline/get?fields1=f1,f2,f3,f4,f5,f6&fields2=f51,f52,f53,f54,f55,f56,f57,f58,f59,f60,f61&klt=101&fqt=1&secid=0.000001&beg=20240101&end=20240110&ut=7eea3edcaed734bea9cbfc24409ed989'

echo "=== 对照：普通 HTTPS（应成功）==="
curl -sS -m 10 -o /dev/null -w 'baidu http_code=%{http_code}\n' https://www.baidu.com || echo "baidu: 失败（整机网络异常）"

echo "=== curl 东财 K 线 API ==="
if curl -sS -m 20 -A 'Mozilla/5.0' -o /tmp/em_test.json -w 'eastmoney http_code=%{http_code} bytes=%{size_download}\n' "$URL"; then
  head -c 120 /tmp/em_test.json
  echo ""
else
  echo "系统 curl 失败 (52 等)。浏览器能开时，试 curl_cffi："
  echo "  pip install curl_cffi"
fi

echo ""
echo "=== curl_cffi（模拟 Chrome，浏览器能开时常可用）==="
# shellcheck source=lib/venv.sh
source "$(dirname "$0")/lib/venv.sh"
activate_project_venv
if python -c "import curl_cffi" 2>/dev/null; then
  if python scripts/test_curl_cffi_once.py; then
    echo "→ 用 ./scripts/fetch-daily-curl.sh 拉数"
  else
    echo ""
    echo "curl_cffi 全部失败时的可行方案："
    echo "  1) 手机热点后重试 test-eastmoney.sh"
    echo "  2) 浏览器 F12 → Network → stock/kline/get → Copy as cURL，在终端试能否 200"
    echo "  3) 同花顺/券商导出 CSV → data/000001_daily.csv（见 docs/D-manual-csv.md）"
    echo "  4) 注册 Tushare token，后续可接 TushareFetcher"
  fi
else
  echo "未安装: pip install -r scripts/requirements-fetch.txt"
fi

echo ""
echo "=== akshare/requests 直连（需 .venv 或 qenv）==="
# shellcheck source=lib/venv.sh
source "$(dirname "$0")/lib/venv.sh"
activate_project_venv
if command -v python >/dev/null 2>&1; then
  if python scripts/test_akshare_once.py 2>/dev/null; then
    echo "akshare ok → AKTools / FetchDailyCsv 可用"
  else
    echo "akshare/requests 失败（与 Python 3.12/3.14 无关）→ 用: ./scripts/fetch-daily-curl.sh 000001"
  fi
else
  echo "无 python venv，跳过"
fi
