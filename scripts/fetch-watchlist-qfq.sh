#!/usr/bin/env bash
# 对 watchlist 逐只拉 qfq 日线
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WL="${1:-$ROOT/data/universe/watchlist.txt}"
while IFS= read -r sym || [[ -n "$sym" ]]; do
  sym="${sym%%#*}"
  sym="$(echo "$sym" | tr -d '[:space:]')"
  [[ -z "$sym" ]] && continue
  [[ "$sym" =~ ^# ]] && continue
  echo "fetch qfq: $sym"
  "$ROOT/scripts/fetch-daily-curl.sh" "$sym"
done < "$WL"
