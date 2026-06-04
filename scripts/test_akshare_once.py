#!/usr/bin/env python3
import urllib.request

urllib.request.getproxies = lambda: {}  # type: ignore[method-assign]

import akshare as ak

df = ak.stock_zh_a_hist(
    symbol="000001",
    period="daily",
    start_date="20240101",
    end_date="20240110",
    adjust="qfq",
)
print(f"akshare ok, rows={len(df)}")
