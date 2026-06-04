.PHONY: run ui stop restart compile test agent-cli

PORT ?= 8765

# 产品入口：本地 Web 控制台（UC0–UC4 + Plan + 聊天）
run: ui

ui:
	PORT=$(PORT) ./scripts/crquant-ui.sh

stop:
	@pids=$$(lsof -iTCP:$(PORT) -sTCP:LISTEN -t 2>/dev/null || true); \
	if [ -n "$$pids" ]; then \
	  echo "Stopping UI on port $(PORT): $$pids"; \
	  kill $$pids 2>/dev/null || true; \
	  sleep 1; \
	else \
	  echo "No listener on port $(PORT)"; \
	fi

restart: stop ui

compile:
	mill crquant.compile

test:
	mill crquant.test

# 调试 cr-agent 终端（plan / chat），不是 Web UI
agent-cli:
	mill cragentCli.run
