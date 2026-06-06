# 用户策略创建

## 存储

- `data/strategies/user-index.json` — 用户策略元数据
- `data/strategies/{id}.sc` — 用户脚本
- `resources/strategies/_starter.sc` — B1 入门骨架 seed

## API

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/strategies` | `{id, title}` 创建 |
| GET | `/api/strategies/sdk-api` | SDK 文档含 starter |
| POST | `/api/strategies/{id}/source/reset` | 用户→starter；内置→builtin |

## Agent

- `crquant_propose_create_strategy` — pending 创建用户策略
- `crquant_propose_strategy_script` — 支持用户 id

## UI

- `/strategies` — 「+ 创建策略」
- `/strategy` — API 参考、AI 对话改稿
- `/?strategyId=&dock=chat` — 控制台预填改稿上下文
