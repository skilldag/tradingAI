#!/usr/bin/env bash
# crquant Web 控制台（Scala / JDK HttpServer）
# 端口占用时: PORT=8766 ./scripts/crquant-ui.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
PORT="${PORT:-8765}"
if command -v lsof >/dev/null 2>&1; then
  if lsof -iTCP:"$PORT" -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo "端口 $PORT 已被占用。可先结束旧进程，或换端口启动，例如:"
    echo "  lsof -i :$PORT"
    echo "  PORT=8766 ./scripts/crquant-ui.sh"
    exit 1
  fi
fi
exec mill -i crquant.runMain examples.CrquantUi "$PORT" "$@"
