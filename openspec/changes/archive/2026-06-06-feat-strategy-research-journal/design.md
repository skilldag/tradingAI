# Design: feat-strategy-research-journal

见 [docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md](../../docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md)。

R1 要点：

- `ResearchStore` 写 `data/research/runs/` + `curves/`
- `QuantActions.runPortfolioBacktest` 内进程调用 `PortfolioBacktest.run`（非 subprocess）
- `PortfolioBacktestResult` 增加 `equityTimes` 与曲线 dates 对齐
- Agent 链接：`AgentSessionHolder` → `agentLink` 快照，不复制 transcript
