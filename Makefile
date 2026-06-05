.PHONY: run restart stop test _ui-compile _ui-start-java _ui-print-urls

PORT ?= 8765
PIDFILE := .crquant-ui.pid
LOGFILE := out/crquant-ui.log
CPFILE := out/crquant/runClasspath.json
WATCH_INTERVAL ?= 1

UI_WATCH_FIND = find crquant/src crquant/resources \
	cragent/core/src cragent/session/src cragent/graph/src cragent/runsvc/src \
	-type f \( -name '*.scala' -o -name '*.html' -o -name '*.css' -o -name '*.js' \) \
	-exec stat -f '%m %N' {} \; 2>/dev/null | sort | shasum | awk '{print $$1}'

# 编译 + 后台 UI + 源码热更（Ctrl+C 停止；Mill 空闲时可 make test）
run:
	@if command -v lsof >/dev/null 2>&1 && lsof -iTCP:$(PORT) -sTCP:LISTEN -t >/dev/null 2>&1; then \
	  echo "端口 $(PORT) 已占用。make restart 或 make stop"; exit 1; \
	fi
	@trap 'echo; echo "停止…"; $(MAKE) --no-print-directory stop; exit 0' INT TERM; \
	_fingerprint() { $(UI_WATCH_FIND); }; \
	_compile_and_restart() { \
		$(MAKE) --no-print-directory _ui-compile || { echo "编译失败" >&2; return 1; }; \
		$(MAKE) --no-print-directory stop; \
		$(MAKE) --no-print-directory _ui-start-java; \
		$(MAKE) --no-print-directory _ui-print-urls; \
	}; \
	_compile_and_restart; \
	echo "热更已开启（保存源码自动重启）；日志: $(LOGFILE)"; \
	last=$$(_fingerprint); \
	while true; do \
		sleep $(WATCH_INTERVAL); \
		cur=$$(_fingerprint); \
		if [ "$$cur" != "$$last" ]; then \
			sleep 0.35; \
			cur=$$(_fingerprint); \
			if [ "$$cur" = "$$last" ]; then continue; fi; \
			last="$$cur"; \
			echo ""; echo "[watch] $$(date '+%H:%M:%S') 检测到变更"; \
			_compile_and_restart || true; echo ""; \
		fi; \
	done

restart: stop run

stop:
	@if [ -f $(PIDFILE) ]; then \
	  pid=$$(cat $(PIDFILE) 2>/dev/null); \
	  if [ -n "$$pid" ] && kill -0 $$pid 2>/dev/null; then \
	    echo "Stopping UI pid $$pid"; kill $$pid 2>/dev/null || true; sleep 0.3; \
	  fi; rm -f $(PIDFILE); \
	fi
	@pids=$$(lsof -iTCP:$(PORT) -sTCP:LISTEN -t 2>/dev/null || true); \
	if [ -n "$$pids" ]; then \
	  echo "Stopping port $(PORT): $$pids"; kill $$pids 2>/dev/null || true; \
	else \
	  echo "UI 未运行"; \
	fi

test:
	mill crquant.test

_ui-compile:
	@echo "编译 crquant…"
	@mill crquant.compile >/dev/null

_ui-start-java:
	@mkdir -p out
	@CP=$$(python3 -c "import json;from pathlib import Path;d=json.loads(Path('$(CPFILE)').read_text());print(':'.join(x.split(':',3)[-1] if x.startswith(('qref:','ref:')) else x for x in d['value']))"); \
	nohup java -cp "$$CP" examples.CrquantUi $(PORT) >>$(LOGFILE) 2>&1 & \
	echo $$! > $(PIDFILE); sleep 0.6; \
	if ! lsof -iTCP:$(PORT) -sTCP:LISTEN -t >/dev/null 2>&1; then \
	  echo "启动失败: $(LOGFILE)" >&2; tail -20 $(LOGFILE) >&2; rm -f $(PIDFILE); exit 1; \
	fi

_ui-print-urls:
	@echo "http://127.0.0.1:$(PORT)/  |  数据: http://127.0.0.1:$(PORT)/data  |  pid=$$(cat $(PIDFILE))"
