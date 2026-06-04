#!/usr/bin/env python3
"""启动 AKTools，并禁止 requests/urllib 使用系统代理。"""
from __future__ import annotations

import os
import sys
import urllib.request

for key in (
    "HTTP_PROXY",
    "HTTPS_PROXY",
    "ALL_PROXY",
    "http_proxy",
    "https_proxy",
    "all_proxy",
):
    os.environ.pop(key, None)
os.environ["NO_PROXY"] = "*"
os.environ["no_proxy"] = "*"

# macOS 系统代理会通过 getproxies() 注入；强制返回空
urllib.request.getproxies = lambda: {}  # type: ignore[method-assign]

if __name__ == "__main__":
    import runpy

    sys.argv = ["aktools", "--host", "127.0.0.1", "--port", "8080", *sys.argv[1:]]
    runpy.run_module("aktools", run_name="__main__", alter_sys=True)
