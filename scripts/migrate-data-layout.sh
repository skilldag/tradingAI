#!/usr/bin/env bash
# 将旧版 data/{symbol}_daily.csv 迁到 data/daily/raw/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DATA="$ROOT/data"
mkdir -p "$DATA/daily/raw" "$DATA/daily/qfq" "$DATA/calendar" "$DATA/meta" "$DATA/universe"

for f in "$DATA"/*_daily.csv; do
  [[ -e "$f" ]] || continue
  sym="$(basename "$f" _daily.csv)"
  dest="$DATA/daily/raw/${sym}.csv"
  if [[ ! -e "$dest" ]]; then
    mv "$f" "$dest"
    echo "moved $f -> $dest"
  else
    echo "skip (exists): $dest"
  fi
done

if [[ ! -f "$DATA/meta/costs.json" ]]; then
  cat >"$DATA/meta/costs.json" <<'EOF'
{
  "commission_rate": 0.0003,
  "stamp_tax_rate": 0.0005,
  "lot_size": 100,
  "slippage_bps": 0
}
EOF
  echo "wrote $DATA/meta/costs.json"
fi

echo "done. qfq: ./scripts/fetch-daily-curl.sh SYMBOL"
