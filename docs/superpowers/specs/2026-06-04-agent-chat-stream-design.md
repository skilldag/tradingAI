# Agent 对话 SSE 流式 + 思考过程

**目标**：Dock「对话 / 工坊」在 `POST /api/agent/chat/stream` 上实时展示模型 reasoning、tool_call 进度与答案 token；流结束后写入 session、刷新 pending。Plan Tab 仍 2s 轮询。

**依赖**：[2026-06-04-agent-session-design.md](./2026-06-04-agent-session-design.md)、`cragent/core`（`StreamingToolLoop`、`StreamWriter`）

**决策**（brainstorm 2026-06-04）

| 维度 | 选择 |
|------|------|
| 展示 | C：推理全文 + tool_call 进度 + 答案流 |
| 范围 | A：仅 chat/工坊；Plan 不做 |
| 实现 | 方案 1：JDK HttpServer + `JdkSseStreamWriter`，复用 cragent 事件协议 |

**覆盖**：agent-session spec 中「非目标 SSE 流式 chat」由本 spec 取代（仅 chat 路径）。

---

## 1. 非目标

- Plan SSE / 改造 `/api/plan` 轮询
- 历史 turns 重放完整 SSE 时间线
- 引入 Pekko `servermod` 或双 HTTP 进程
- 聊天替代 UC 主轨

---

## 2. 架构

```text
index.html sendChatStream()
  → POST /api/agent/chat/stream (text/event-stream)
       → AgentChatStreamHandler
            → QuantShellAgent.chatStream(msg, JdkSseStreamWriter)
                 → Agent.runTurn(..., Some(writer))  // stream=true
                 → onComplete: SessionStore.appendTurns + compaction
            → SSE: thinking | tool_call | content_delta | conversation_done | error

POST /api/agent/chat  （保留 JSON，供集成测；UI 不调用）
```

---

## 3. SSE 契约

与 `cragent.server.SseStreamWriter` 事件名一致；`conversation_done` 的 data 在 cragent 字段基础上扩展：

```json
{
  "content": "...",
  "thinking": "...",
  "usage": { ... },
  "sessionId": "...",
  "pending": [{ "id": "...", "summary": "..." }]
}
```

| event | data | UI |
|-------|------|-----|
| `thinking` | `content` 或 `delta`；`tool_round`；`replace` | `#liveThinking`，按 round 更新 |
| `tool_call` | `tool_calls: [{ "name", ... }]` | `#liveTools` 追加行 |
| `content_delta` | `delta` | `#liveAnswer` 追加 |
| `conversation_done` | 上表 + `sessionId` / `pending` | 固化 assistant 气泡；`refresh()` pending |
| `error` | `message` | 提示；不 append assistant |

未配置 `CR_AGENT_API_KEY`：`503` + JSON `{"error":"..."}`（不建 SSE），与现 `AgentChatHandler` 一致。

---

## 4. 后端

### 4.1 新增

| 文件 | 职责 |
|------|------|
| `crquant/ui/JdkSseStreamWriter.scala` | 实现 `StreamWriter`；写 `event:` / `data:`；每 emit `flush` |
| `crquant/ui/AgentChatStreamHandler.scala` | POST body 解析；挂 SSE headers；跑 `chatStream` |
| `QuantShellAgent.chatStream` | `stream=true`；`runTurn(..., Some(writer))`；done 前不 append |

### 4.2 修改

| 文件 | 变更 |
|------|------|
| `CrquantAgentConfig.load` | 透传 `apiThinking`；流式路径 `stream=true` |
| `LocalUiServer` | 注册 `/api/agent/chat/stream` |
| `QuantShellAgent.chat`（JSON） | 回复正文**不再**拼接 `[pending: ...]`（仅 structured pending） |

### 4.3 配置

| 变量 | 行为 |
|------|------|
| `CR_AGENT_API_THINKING` | 流式默认 **true**（`CrquantAgentConfig` 可覆盖） |
| `CR_AGENT_STREAM` | UI 流式路径忽略 false，强制 streaming |
| 模型 | 需支持 chat stream；API reasoning 依赖模型 + `apiThinking` |

无 `apiThinking` 时仍有 `StreamingToolLoop.ThinkingPromptSuffix` 与 tool 轮次前的 `thinking` 事件。

### 4.4 线程与中断

- `HttpServer.setExecutor(null)`：单请求串行；与现 `Await` 一致。
- 客户端断开：服务端 `Future` 仍跑完并 `appendTurns`（与现行为一致）。

---

## 5. 前端（`index.html`）

**发送**：`fetch` + `ReadableStream` 解析 SSE（支持 POST body）。

**Live 区**（单次请求）

```text
user bubble（optimistic）
└─ live assistant
     ├─ #liveThinking（默认展开；完成后可折叠）
     ├─ #liveTools
     └─ #liveAnswer
→ conversation_done → chatTurns.push(assistant) → renderChatLog → loadAgentSession → refresh()
```

**历史回放**：`GET /api/agent/session` 的 turn 若有 `reasoningContent` 显示折叠块；有 `toolCalls` 则静态列出工具名；无则仅 `content`。

工坊 Tab 共用 `sendChatStream`，不改 mode 分支。

---

## 6. 测试

| 文件 | 测什么 |
|------|--------|
| `AgentChatStreamIntegration.scala`（或 `JdkSseStreamWriter` 单测） | mock `StreamWriter` 调用 → 响应体含 `event: thinking`；**不**调 OpenAI |

规则：单文件单 `@munit.Test`；`./gradlew` → `mill crquant.test`；先 `make stop`。

---

## 7. 易错点

| 点 | 说明 |
|----|------|
| pending 进正文 | 流式只用 `conversation_done.pending` |
| 双栈 SSE | 不要引 `servermod`/Pekko |
| session 非线程安全 | 单 JVM 串行可接受 |
| `conversation_done` 缺字段 | UI 需容错空 `pending` |
| 集成测仍走 JSON | 保留 `/api/agent/chat`，避免 SSE 解析进测 |

---

## 8. 文档同步

- `todo.md`：聊天 SSE 项改为 in-progress/done 时勾选
- `docs/CR-AGENT-INTEGRATION-zh.md`：主路径改为 `/api/agent/chat/stream`
- `docs/superpowers/specs/2026-06-04-agent-session-design.md`：非目标 SSE 改为「见 chat-stream spec」
