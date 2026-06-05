# Proposal: UC2.5 策略研究记录

## 为什么

量化小白做「csi300 动量 lookback 对比」等研究时，需要记住：运行参数、回测指标、净值曲线、心得笔记、当时 Agent 对话上下文。现有 UC2/UC3 只产出 stdout 与 selection CSV，无结构化历史。

## 做什么

- `data/research/runs/` + `curves/` JSON 分文件存储
- UC3 backtest 内进程执行并自动存档
- `/research` 页面：列表、详情、曲线、笔记 PATCH
- HTTP API：`/api/research/*`

## 不做什么（R1）

- scan 自动存档（R2）
- 多 run 对比 API/UI（R2）
- 正式 research project CRUD（R3）

## 参考

- [docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md](../../docs/superpowers/specs/2026-06-05-strategy-research-journal-design.md)
