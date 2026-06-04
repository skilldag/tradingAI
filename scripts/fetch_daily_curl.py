#!/usr/bin/env python3
"""
东财 K 线 → crquant CSV。
优先 curl_cffi（模拟 Chrome TLS，浏览器能开、系统 curl 52 时常有效），否则回退系统 curl。

用法: python scripts/fetch_daily_curl.py [symbol] [start_yyyymmdd] [end_yyyymmdd]
"""
from __future__ import annotations

import json
import subprocess
import sys
import time
from datetime import datetime, timedelta
from pathlib import Path
from typing import Any
from urllib.parse import urlencode

ROOT = Path(__file__).resolve().parents[1]
DATA_DIR = ROOT / "data"
UT = "7eea3edcaed734bea9cbfc24409ed989"
API_URL = "https://push2his.eastmoney.com/api/qt/stock/kline/get"
CURL_HEADERS = [
    "User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36",
    "Referer: https://quote.eastmoney.com/",
    "Accept: application/json,text/plain,*/*",
]


def market_code(symbol: str) -> int:
    return 1 if symbol.startswith("6") else 0


def api_params(symbol: str, start: str, end: str, adjust: str = "qfq") -> dict[str, str]:
    adjust_map = {"qfq": "1", "hfq": "2", "": "0"}
    return {
        "fields1": "f1,f2,f3,f4,f5,f6",
        "fields2": "f51,f52,f53,f54,f55,f56,f57,f58,f59,f60,f61,f116",
        "ut": UT,
        "klt": "101",
        "fqt": adjust_map.get(adjust, "1"),
        "secid": f"{market_code(symbol)}.{symbol}",
        "beg": start,
        "end": end,
    }


def curl_env() -> dict[str, str]:
    env = {
        k: v
        for k, v in __import__("os").environ.items()
        if k.lower() not in ("http_proxy", "https_proxy", "all_proxy")
    }
    env["NO_PROXY"] = "*"
    return env


def _eastmoney_quote_url(symbol: str) -> str:
    prefix = "sh" if symbol.startswith("6") else "sz"
    return f"https://quote.eastmoney.com/{prefix}{symbol}.html"


# 按顺序尝试的浏览器指纹（东财对不同 TLS 策略不一）
CFFI_IMPERSONATES = (
    "chrome120",
    "chrome110",
    "safari17_0",
    "edge101",
)


def fetch_json_cffi_one(
    symbol: str,
    start: str,
    end: str,
    adjust: str,
    impersonate: str,
) -> dict[str, Any]:
    from curl_cffi import requests as cffi_requests

    params = api_params(symbol, start, end, adjust)
    referer = _eastmoney_quote_url(symbol)
    proxies = {"http": None, "https": None}
    with cffi_requests.Session(impersonate=impersonate) as session:
        session.get(referer, timeout=60, proxies=proxies)
        time.sleep(0.2)
        r = session.get(
            API_URL,
            params=params,
            timeout=120,
            proxies=proxies,
            headers={"Referer": referer},
        )
    r.raise_for_status()
    return r.json()


def fetch_json_cffi(symbol: str, start: str, end: str, adjust: str = "qfq") -> dict[str, Any]:
    errors: list[str] = []
    for imp in CFFI_IMPERSONATES:
        try:
            return fetch_json_cffi_one(symbol, start, end, adjust, imp)
        except Exception as e:
            errors.append(f"{imp}: {e}")
            time.sleep(0.5)
    raise RuntimeError("curl_cffi all profiles failed: " + "; ".join(errors))


def fetch_json_subprocess(
    symbol: str, start: str, end: str, adjust: str = "qfq", retries: int = 3
) -> dict[str, Any]:
    full = f"{API_URL}?{urlencode(api_params(symbol, start, end, adjust))}"
    header_args: list[str] = []
    for h in CURL_HEADERS:
        header_args.extend(["-H", h])
    args = [
        "curl", "-sS", "--compressed", "--http1.1", "-4", "-m", "120", *header_args, full
    ]
    last_err = ""
    for attempt in range(1, retries + 1):
        proc = subprocess.run(
            args, capture_output=True, text=True, env=curl_env(), check=False
        )
        if proc.returncode == 0 and proc.stdout.strip():
            try:
                return json.loads(proc.stdout)
            except json.JSONDecodeError as e:
                last_err = f"invalid json: {e}"
        else:
            last_err = proc.stderr.strip() or f"exit {proc.returncode}"
        if attempt < retries:
            time.sleep(1.5 * attempt)
    raise RuntimeError(f"system curl failed: {last_err}")


def fetch_json(symbol: str, start: str, end: str, adjust: str = "qfq", retries: int = 3) -> dict[str, Any]:
    errors: list[str] = []
    try:
        return fetch_json_cffi(symbol, start, end, adjust)
    except ImportError:
        errors.append("curl_cffi 未安装: pip install curl_cffi")
    except Exception as e:
        errors.append(f"curl_cffi: {e}")
    try:
        return fetch_json_subprocess(symbol, start, end, adjust, retries)
    except Exception as e:
        errors.append(f"system curl: {e}")
    raise RuntimeError(f"({start}..{end}) " + "; ".join(errors))


def iter_date_chunks(start: str, end: str, days: int = 120):
    d0 = datetime.strptime(start, "%Y%m%d").date()
    d1 = datetime.strptime(end, "%Y%m%d").date()
    cur = d0
    while cur <= d1:
        chunk_end = min(cur + timedelta(days=days - 1), d1)
        yield cur.strftime("%Y%m%d"), chunk_end.strftime("%Y%m%d")
        cur = chunk_end + timedelta(days=1)


def fetch_klines_chunked(symbol: str, start: str, end: str) -> list[str]:
    all_lines: list[str] = []
    chunk_days = int(__import__("os").environ.get("EM_CHUNK_DAYS", "120"))
    chunks = list(iter_date_chunks(start, end, chunk_days))
    failed: list[str] = []
    for i, (beg, fin) in enumerate(chunks, 1):
        print(f"  fetch {symbol} {beg}..{fin} ({i}/{len(chunks)})", file=sys.stderr)
        try:
            body = fetch_json(symbol, beg, fin)
        except RuntimeError as e:
            failed.append(f"{beg}..{fin}")
            print(f"  warn: {e}", file=sys.stderr)
            time.sleep(2.0)
            continue
        klines = (body.get("data") or {}).get("klines") or []
        if not klines:
            print(f"  warn: empty chunk {beg}..{fin}", file=sys.stderr)
        all_lines.extend(klines)
        time.sleep(0.5)
    if failed:
        print(f"  failed chunks: {', '.join(failed)}", file=sys.stderr)
        print(
            "  提示: pip install curl_cffi；或换热点后重试",
            file=sys.stderr,
        )
    seen: set[str] = set()
    unique: list[str] = []
    for line in all_lines:
        day = line.split(",", 1)[0]
        if day not in seen:
            seen.add(day)
            unique.append(line)
    return unique


def klines_to_csv_rows(klines: list[str]) -> list[str]:
    rows: list[str] = []
    for line in klines:
        parts = line.split(",")
        if len(parts) < 6:
            continue
        day, o, c, h, l, vol = parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]
        if "T" in day:
            t = day if day.endswith("Z") else f"{day}Z"
        elif len(day) == 10 and day[4] == "-":
            t = f"{day}T00:00:00Z"
        else:
            d = datetime.strptime(day, "%Y%m%d")
            t = d.strftime("%Y-%m-%dT00:00:00Z")
        rows.append(f"{t},{o},{h},{l},{c},{vol}")
    return sorted(rows, key=lambda r: r.split(",", 1)[0])


def main() -> None:
    symbol = sys.argv[1] if len(sys.argv) > 1 else "000001"
    start = sys.argv[2] if len(sys.argv) > 2 else "20200101"
    end = sys.argv[3] if len(sys.argv) > 3 else datetime.now().strftime("%Y%m%d")

    klines = fetch_klines_chunked(symbol, start, end)
    if not klines:
        raise RuntimeError(
            f"no klines for {symbol} ({start}..{end}); "
            "try: pip install curl_cffi && ./scripts/fetch-daily-curl.sh"
        )

    out_dir = DATA_DIR / "daily" / "qfq"
    out_dir.mkdir(parents=True, exist_ok=True)
    out = out_dir / f"{symbol}.csv"
    tmp = out.with_suffix(".csv.tmp")
    lines = ["time,open,high,low,close,volume", *klines_to_csv_rows(klines)]
    tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    tmp.replace(out)

    print(f"symbol: {symbol}  range: {start} .. {end}")
    print(f"bars:   {len(klines)}")
    print(f"csv:    {out}")
    print("回测: mill crquant.runMain examples.MyCsvBacktest", symbol)


if __name__ == "__main__":
    main()
