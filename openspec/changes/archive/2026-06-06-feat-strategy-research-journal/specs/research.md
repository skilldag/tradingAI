# Spec Delta: research journal

## 写盘

`data/research/runs/{id}.json` · `data/research/curves/{id}.json`（与 `data/universe/` 并列，行情仍只读）。

## API

| 方法 | 路径 |
|------|------|
| GET | `/api/research/runs` |
| GET | `/api/research/runs/{id}` |
| GET | `/api/research/runs/{id}/curve` |
| PATCH | `/api/research/runs/{id}` body `{note}` |
| DELETE | `/api/research/runs/{id}` |

## UI

`/research` — 研究 run 列表、详情、净值折线、笔记编辑。

## 触发

UC3 backtest 成功 → 自动 `ResearchStore.appendBacktest`。
