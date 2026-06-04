#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
unset HTTP_PROXY HTTPS_PROXY ALL_PROXY http_proxy https_proxy all_proxy
export NO_PROXY='*'
# shellcheck source=lib/venv.sh
source "$(dirname "$0")/lib/venv.sh"
activate_project_venv
exec python scripts/fetch_daily_curl.py "$@"
