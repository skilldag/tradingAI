# shellcheck shell=bash
# 优先 .venv，其次 qenv。用法: source "$(dirname "$0")/lib/venv.sh"; activate_project_venv
activate_project_venv() {
  local root
  root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
  if [[ -d "$root/.venv/bin" ]]; then
    # shellcheck source=/dev/null
    source "$root/.venv/bin/activate"
  elif [[ -d "$root/qenv/bin" ]]; then
    # shellcheck source=/dev/null
    source "$root/qenv/bin/activate"
  fi
}
