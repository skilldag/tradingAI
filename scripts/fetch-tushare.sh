#!/usr/bin/env bash
# Tushare → data/{symbol}_daily.csv（需 export TUSHARE_TOKEN=...）
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -z "${TUSHARE_TOKEN:-}" ]]; then
  echo "请先: export TUSHARE_TOKEN='你的token'" >&2
  exit 1
fi
mill crquant.runMain examples.FetchTushareCsv "$@"
