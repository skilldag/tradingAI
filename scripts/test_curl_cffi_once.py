#!/usr/bin/env python3
"""诊断：curl_cffi 各浏览器指纹访问东财（打印详细错误）。"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from fetch_daily_curl import CFFI_IMPERSONATES, fetch_json_cffi, fetch_json_cffi_one


def main() -> int:
    try:
        import curl_cffi  # noqa: F401
    except ImportError:
        print("curl_cffi 未安装: pip install -r scripts/requirements-fetch.txt")
        return 1

    print("curl_cffi version:", __import__("curl_cffi").__version__)
    errors: list[str] = []
    for imp in CFFI_IMPERSONATES:
        try:
            body = fetch_json_cffi_one("000001", "20240101", "20240110", "qfq", imp)
            n = len((body.get("data") or {}).get("klines") or [])
            print(f"OK  profile={imp}  klines={n}")
            return 0
        except Exception as e:
            msg = f"FAIL profile={imp}: {type(e).__name__}: {e}"
            print(msg)
            errors.append(msg)

    print("--- 聚合重试 ---")
    try:
        body = fetch_json_cffi("000001", "20240101", "20240110")
        n = len((body.get("data") or {}).get("klines") or [])
        print(f"OK  fetch_json_cffi  klines={n}")
        return 0
    except Exception as e:
        print(f"FAIL fetch_json_cffi: {e}")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
