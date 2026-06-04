#!/usr/bin/env bash
# 启动 AKTools（拉数前在终端 1 运行）。关闭代理，避免东财 ProxyError。
set -euo pipefail
cd "$(dirname "$0")/.."

unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy
export NO_PROXY="*"
export no_proxy="*"

# shellcheck source=lib/venv.sh
source "$(dirname "$0")/lib/venv.sh"
activate_project_venv

echo "AKTools: http://127.0.0.1:8080 (proxy env + system proxy disabled)"
echo "若 stock_zh_a_hist 仍 500：本机 requests 连东财失败，请用 ./scripts/fetch-daily-curl.sh"
echo "Diagnose: ./scripts/test-eastmoney.sh"
echo "Optional: pip install 'uvicorn[standard]'  # 去掉 WebSocket 警告"
exec python scripts/run_aktools_no_proxy.py
