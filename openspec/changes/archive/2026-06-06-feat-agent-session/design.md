# Design: Agent Session

详见 [docs/superpowers/specs/2026-06-04-agent-session-design.md](../../../docs/superpowers/specs/2026-06-04-agent-session-design.md)。

## 核心类

| 路径 | 职责 |
|------|------|
| `cragent/session/SessionStore.scala` | +listSessions / startNewSession / mergeSessionsIntoActive |
| `cragent/session/SessionCompactionRunner.scala` | 从 servermod 迁入 |
| `crquant/agent/QuantShellAgent.scala` | runTurn + compaction |
| `crquant/ui/AgentSessionHolder.scala` | 进程单例 SessionStore |
| `crquant/ui/AgentSessionHandler.scala` | GET/POST session API |
| `crquant/ui/AgentChatHandler.scala` | 注入 store，返回 sessionId |
| `crquant/resources/ui/index.html` | 线程 UI + 历史合并 |

## 合并格式（active.summary）

```text
### Merged from [s_1717_abc · 动量策略探讨]
<源 session summary 或 label>

### Merged from [s_1718_def · 建池建议]
...
```
