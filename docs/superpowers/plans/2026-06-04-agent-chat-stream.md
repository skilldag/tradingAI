# Agent Chat SSE Stream Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dock 对话/工坊通过 `POST /api/agent/chat/stream` 实时展示 reasoning、tool_call 与答案 token，结束后写 session 并刷新 pending。

**Architecture:** `JdkSseStreamWriter` 实现 cragent `StreamWriter`，在 JDK `HttpServer` 上写 SSE；`QuantShellAgent.chatStream` 以 `stream=true` 调用 `runTurn`；`index.html` 用 `fetch` + 流解析消费事件。

**Tech Stack:** Scala 3.8.3, Mill, cragentCore, JDK HttpServer, munit 集成测

**Spec:** [2026-06-04-agent-chat-stream-design.md](../specs/2026-06-04-agent-chat-stream-design.md)

---

## 文件清单

| 操作 | 路径 |
|------|------|
| 创建 | `crquant/src/crquant/ui/JdkSseStreamWriter.scala` |
| 创建 | `crquant/src/crquant/ui/AgentChatStreamHandler.scala` |
| 创建 | `crquant/test/src/crquant/ui/JdkSseStreamWriterIntegration.scala` |
| 修改 | `crquant/src/crquant/agent/CrquantAgentConfig.scala` |
| 修改 | `crquant/src/crquant/agent/QuantShellAgent.scala` |
| 修改 | `crquant/src/crquant/ui/LocalUiServer.scala` |
| 修改 | `crquant/src/crquant/ui/AgentSessionJson.scala` |
| 修改 | `crquant/resources/ui/index.html` |
| 修改 | `todo.md`, `docs/CR-AGENT-INTEGRATION-zh.md` |

---

### Task 1: `JdkSseStreamWriter`

**Files:**
- Create: `crquant/src/crquant/ui/JdkSseStreamWriter.scala`
- Test: `crquant/test/src/crquant/ui/JdkSseStreamWriterIntegration.scala`

- [ ] **Step 1: 写集成测**

```scala
package crquant.ui

import cragent.message.{TokenUsage, ToolCall}
import cragent.stream.StreamEvents
import io.circe.Json
import munit.FunSuite
import java.io.ByteArrayOutputStream

class JdkSseStreamWriterIntegration extends FunSuite:

  test("sse writer emits thinking tool_call content_delta and extended conversation_done") {
    val buf = new ByteArrayOutputStream()
    val w = new JdkSseStreamWriter(buf, sessionId = "sess-1", pendingProvider = () => """[{"id":"p1","summary":"scan"}]""")
    w.writeThinking("plan step", toolRound = 0, replace = true)
    w.writeToolCall(List(ToolCall("t1", "crquant_pool_status", Map.empty)))
    w.writeContentDelta("hel")
    w.writeContentDelta("lo")
    w.complete("hello", "plan step", Some(TokenUsage(1, 2, 3)))
    val out = buf.toString("UTF-8")
    assert(out.contains(s"event: ${StreamEvents.Thinking}"))
    assert(out.contains("plan step"))
    assert(out.contains(s"event: ${StreamEvents.ToolCall}"))
    assert(out.contains("crquant_pool_status"))
    assert(out.contains(s"event: ${StreamEvents.ContentDelta}"))
    assert(out.contains(s"event: ${StreamEvents.ConversationDone}"))
    assert(out.contains(""""sessionId":"sess-1""""))
    assert(out.contains(""""id":"p1""""))
    assert(out.contains(""""content":"hello""""))
  }
```

- [ ] **Step 2: 运行确认失败**

```bash
make stop && mill crquant.test -i crquant.ui.JdkSseStreamWriterIntegration
```

Expected: FAIL（`JdkSseStreamWriter` not found）

- [ ] **Step 3: 实现 `JdkSseStreamWriter`**

```scala
package crquant.ui

import com.sun.net.httpserver.HttpExchange
import cragent.message.{TokenUsage, ToolCall}
import cragent.stream.{StreamEvents, StreamWriter}
import io.circe.*
import io.circe.syntax.*
import java.io.OutputStream
import java.nio.charset.StandardCharsets

final class JdkSseStreamWriter(
    private val out: OutputStream,
    sessionId: String,
    pendingProvider: () => String,
) extends StreamWriter:
  private def emit(eventType: String, data: Json): Unit =
    val payload =
      s"event: $eventType\ndata: ${data.noSpaces}\n\n"
    out.write(payload.getBytes(StandardCharsets.UTF_8))
    out.flush()

  def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit =
    emit(
      StreamEvents.Thinking,
      Json.obj(
        "content" -> Json.fromString(content),
        "replace" -> Json.fromBoolean(replace),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeThinkingDelta(delta: String, toolRound: Int): Unit =
    emit(
      StreamEvents.Thinking,
      Json.obj(
        "delta" -> Json.fromString(delta),
        "replace" -> Json.fromBoolean(false),
        "tool_round" -> Json.fromInt(toolRound),
      ),
    )

  def writeContentDelta(delta: String): Unit =
    emit(StreamEvents.ContentDelta, Json.obj("delta" -> Json.fromString(delta)))

  def writeToolCall(toolCalls: List[ToolCall]): Unit =
    emit(StreamEvents.ToolCall, Json.obj("tool_calls" -> toolCalls.asJson))

  def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit =
    val pending = parse(pendingProvider()).getOrElse(Json.arr())
    emit(
      StreamEvents.ConversationDone,
      Json.obj(
        "content" -> Json.fromString(content),
        "thinking" -> Json.fromString(thinking),
        "usage" -> usage.fold(Json.Null)(_.asJson),
        "sessionId" -> Json.fromString(sessionId),
        "pending" -> pending,
      ),
    )

  def completePlan(content: String): Unit = ()

  def error(message: String): Unit =
    emit(StreamEvents.Error, Json.obj("message" -> Json.fromString(message)))

object JdkSseStreamWriter:
  def open(ex: HttpExchange, sessionId: String, pendingProvider: () => String): JdkSseStreamWriter =
    ex.getResponseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
    ex.getResponseHeaders.add("Cache-Control", "no-cache")
    ex.sendResponseHeaders(200, 0)
    new JdkSseStreamWriter(ex.getResponseBody, sessionId, pendingProvider)
```

- [ ] **Step 4: 运行确认通过**

```bash
make stop && mill crquant.test -i crquant.ui.JdkSseStreamWriterIntegration
```

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add crquant/src/crquant/ui/JdkSseStreamWriter.scala crquant/test/src/crquant/ui/JdkSseStreamWriterIntegration.scala
git commit -m "feat(ui): add JdkSseStreamWriter for agent chat SSE"
```

---

### Task 2: Agent 配置与 `chatStream`

**Files:**
- Modify: `crquant/src/crquant/agent/CrquantAgentConfig.scala`
- Modify: `crquant/src/crquant/agent/QuantShellAgent.scala`

- [ ] **Step 1: 扩展 `CrquantAgentConfig`**

```scala
def load(stream: Boolean = false, defaultMaxSteps: Int = 15, defaultApiThinking: Boolean = false): AgentConfig =
  val env = EnvLoader.load()
  AgentConfig(
    // ... existing fields ...
    stream = if stream then true else env.getOrElse("CR_AGENT_STREAM", "true").toBoolean,
    apiThinking = env.getOrElse("CR_AGENT_API_THINKING", defaultApiThinking.toString).toBoolean,
    // ...
  )

def forStreaming(defaultMaxSteps: Int = 15): AgentConfig =
  load(stream = true, defaultMaxSteps = defaultMaxSteps, defaultApiThinking = true)
```

- [ ] **Step 2: `QuantShellAgent` 增加 `chatStream`，JSON `chat` 去掉 pending 拼正文**

在 `QuantShellAgent` 中：

- 构造 **两个** config 不必须；流式 handler 用 `CrquantAgentConfig.forStreaming()` 建**独立** `Agent` 实例，或 `lazy val streamingAgent` 避免改现有非流式 `agent` 字段行为。
- 新增方法：

```scala
def chatStream(userMessage: String, writer: cragent.stream.StreamWriter): Future[Unit] =
  val streamConfig = CrquantAgentConfig.forStreaming()
  val streamClient = new OpenAIClient(streamConfig)
  val streamAgent  = new Agent(streamConfig, streamClient, registry)
  val session      = store.activeSession
  val working      = WorkingContext.build(session, store.currentTree)
  val systemPrompt = s"${QuantShellAgent.SystemPrompt}\n\n${working.contextBlock}"
  streamAgent.runTurn(systemPrompt, userMessage, working.recentMessages, Some(writer)).map {
    case (_, turnMessages) =>
      store.appendTurns(turnMessages)
      SessionCompactionRunner.maybeSchedule(store, streamClient, streamConfig)
  }
```

- 修改现有 `chat()`：`val extra = ...` 删除，`(reply, pendingJson, store.activeSession.id)` 中 `reply` 不再拼接 `[pending: ...]`。

- [ ] **Step 3: 编译**

```bash
make stop && mill crquant.compile
```

Expected: success

- [ ] **Step 4: Commit**

```bash
git add crquant/src/crquant/agent/CrquantAgentConfig.scala crquant/src/crquant/agent/QuantShellAgent.scala
git commit -m "feat(agent): add chatStream with streaming config"
```

---

### Task 3: `AgentChatStreamHandler` + 路由

**Files:**
- Create: `crquant/src/crquant/ui/AgentChatStreamHandler.scala`
- Modify: `crquant/src/crquant/ui/LocalUiServer.scala`

- [ ] **Step 1: 实现 Handler**

```scala
package crquant.ui

import com.sun.net.httpserver.{HttpExchange, HttpHandler}
import crquant.agent.QuantShellAgent
import java.nio.file.Path
import scala.concurrent.Await
import scala.concurrent.duration.Duration
import scala.concurrent.ExecutionContext.Implicits.global
import scala.util.{Failure, Success}

final class AgentChatStreamHandler(root: Path) extends HttpHandler:
  def handle(ex: HttpExchange): Unit =
    if ex.getRequestMethod != "POST" then
      LocalUiServer.respondJson(ex, 405, """{"error":"method not allowed"}""")
    else
      val body = new String(ex.getRequestBody.readAllBytes(), "UTF-8")
      val msg  = UiJson.field(body, "message").getOrElse("").trim
      if msg.isEmpty then
        LocalUiServer.respondJson(ex, 400, """{"error":"empty message"}""")
      else
        val store = AgentSessionHolder.store
        val agent = QuantShellAgent(root, store)
        if !agent.isConfigured then
          LocalUiServer.respondJson(ex, 503, """{"error":"未配置 CR_AGENT_API_KEY（或 .env）"}""")
        else
          val sessionId = store.activeSession.id
          val writer = JdkSseStreamWriter.open(ex, sessionId, () => agent.pendingJsonForStream)
          try
            Await.result(agent.chatStream(msg, writer), Duration(300, "seconds"))
          catch
            case e: Exception =>
              writer.error(e.getMessage)
              writer.closeSafely()
```

在 `QuantShellAgent` 暴露 `def pendingJsonForStream: String`（复用 private `pendingJson` 逻辑）。

`JdkSseStreamWriter` 增加 `def closeSafely(): Unit = try out.close() catch case _: Exception => ()`（`complete` 后 handler 再 close exchange）。

**注意：** `pendingProvider` 在 `complete()` 时求值，以包含本轮 tool 产生的 pending。

- [ ] **Step 2: 注册路由**

`LocalUiServer.start` 增加：

```scala
server.createContext("/api/agent/chat/stream", new AgentChatStreamHandler(root))
```

- [ ] **Step 3: 编译 + 现有测**

```bash
make stop && mill crquant.test
```

Expected: 全部 PASS（无 OpenAI 调用）

- [ ] **Step 4: Commit**

```bash
git add crquant/src/crquant/ui/AgentChatStreamHandler.scala crquant/src/crquant/ui/LocalUiServer.scala crquant/src/crquant/agent/QuantShellAgent.scala
git commit -m "feat(ui): add POST /api/agent/chat/stream SSE handler"
```

---

### Task 4: 前端流式消费 + 历史 reasoning

**Files:**
- Modify: `crquant/resources/ui/index.html`
- Modify: `crquant/src/crquant/ui/AgentSessionJson.scala`

- [ ] **Step 1: `AgentSessionJson` 输出 reasoning / toolCalls**

```scala
turns.map { t =>
  val base = s"""{"role":"${t.role}","content":"${UiJson.esc(t.content)}""""
  val reason = t.reasoningContent.fold("")(r => s""","reasoningContent":"${UiJson.esc(r)}"""")
  val tools = t.toolCalls.fold("")(tc =>
    s""","toolCalls":[${tc.map(x => s"""{"name":"${UiJson.esc(x.name)}"}""").mkString(",")}]"""
  )
  base + reason + tools + "}"
}.mkString(",")
```

- [ ] **Step 2: CSS**（`index.html` `<style>`）

```css
.chat-live { background: #121820; border-left: 3px solid #3d5a80; padding: 8px 10px; margin-top: 4px; }
.chat-live-thinking { color: var(--dim); font-size: 12px; white-space: pre-wrap; max-height: 120px; overflow-y: auto; }
.chat-live-tools { color: #8ab4f8; font-size: 12px; margin-top: 6px; }
.chat-live-tools div::before { content: "⚙ "; }
.chat-reasoning { color: var(--dim); font-size: 12px; margin-top: 4px; }
.chat-reasoning summary { cursor: pointer; }
```

- [ ] **Step 3: `parseSseChunk(buffer)` + `sendChatStream()`**

替换 `sendChat` 核心路径（`dockSubmit` / Enter 仍调 `sendChat` → 内部改调 `sendChatStream`）：

```javascript
function appendSseEvent(state, event, data) {
  if (event === "thinking") {
    if (data.replace && data.content != null) state.thinking = data.content;
    else if (data.delta) state.thinking = (state.thinking || "") + data.delta;
    else if (data.content) state.thinking = (state.thinking || "") + data.content;
  } else if (event === "tool_call") {
    (data.tool_calls || []).forEach((tc) => {
      state.tools.push(tc.name || "tool");
    });
  } else if (event === "content_delta" && data.delta) {
    state.answer = (state.answer || "") + data.delta;
  } else if (event === "conversation_done") {
    state.done = data;
  } else if (event === "error") {
    state.error = data.message || "error";
  }
}

function renderLiveAssistant(state) {
  const el = $("chatLog");
  let live = el.querySelector(".chat-live");
  if (!live) {
    live = document.createElement("div");
    live.className = "chat-turn assistant chat-live";
    el.appendChild(live);
  }
  live.innerHTML = "";
  if (state.thinking) {
    const th = document.createElement("div");
    th.className = "chat-live-thinking";
    th.textContent = state.thinking;
    live.appendChild(th);
  }
  if (state.tools.length) {
    const tl = document.createElement("div");
    tl.className = "chat-live-tools";
    state.tools.forEach((name) => {
      const row = document.createElement("div");
      row.textContent = "调用 " + name + "…";
      tl.appendChild(row);
    });
    live.appendChild(tl);
  }
  const ans = document.createElement("div");
  ans.textContent = "Agent: " + (state.answer || "");
  live.appendChild(ans);
  scrollChatLog();
}

async function sendChatStream() {
  const msg = $("composer").value.trim();
  if (!msg || busy) return;
  setDockExpanded(true);
  $("composer").value = "";
  chatTurns.push({ role: "user", content: msg });
  setBusy(true);
  renderChatLog();
  const liveState = { thinking: "", tools: [], answer: "", done: null, error: null };
  renderLiveAssistant(liveState);
  try {
    const res = await fetch("/api/agent/chat/stream", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ message: msg }),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({ error: res.statusText }));
      throw new Error(err.error || res.statusText);
    }
    const reader = res.body.getReader();
    const dec = new TextDecoder();
    let buf = "";
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buf += dec.decode(value, { stream: true });
      const parts = buf.split("\n\n");
      buf = parts.pop() || "";
      for (const block of parts) {
        let ev = "message";
        let dataLine = "";
        block.split("\n").forEach((line) => {
          if (line.startsWith("event:")) ev = line.slice(6).trim();
          if (line.startsWith("data:")) dataLine = line.slice(5).trim();
        });
        if (!dataLine) continue;
        const data = JSON.parse(dataLine);
        appendSseEvent(liveState, ev, data);
        if (liveState.error) throw new Error(liveState.error);
        renderLiveAssistant(liveState);
      }
    }
    const d = liveState.done;
    if (d) {
      chatTurns.push({
        role: "assistant",
        content: d.content || liveState.answer || "(无回复)",
        reasoningContent: d.thinking || liveState.thinking || "",
      });
    }
    renderChatLog();
    await loadAgentSession();
    await refresh();
  } catch (e) {
    chatTurns.pop();
    renderChatLog();
    $("chatLog").innerHTML = `<div class="chat-hint">错误: ${e.message}</div>`;
  } finally {
    setBusy(false);
  }
}
```

`renderChatLog` 中对 assistant turn 增加：

```javascript
if (t.reasoningContent) {
  const det = document.createElement("details");
  det.className = "chat-reasoning";
  det.innerHTML = "<summary>推理</summary>";
  det.appendChild(document.createTextNode(t.reasoningContent));
  d.appendChild(det);
}
```

- [ ] **Step 4: 手动验证**

```bash
make run
# 配置 CR_AGENT_API_KEY 后 Dock 发消息，应看到推理区、工具行、答案逐字增加
```

- [ ] **Step 5: Commit**

```bash
git add crquant/resources/ui/index.html crquant/src/crquant/ui/AgentSessionJson.scala
git commit -m "feat(ui): stream agent chat via SSE in Dock"
```

---

### Task 5: 文档

**Files:** `todo.md`, `docs/CR-AGENT-INTEGRATION-zh.md`

- [ ] **Step 1:** `todo.md` 将「聊天 SSE 流式」标为 `[x]`
- [ ] **Step 2:** `CR-AGENT-INTEGRATION-zh.md` 主路径改为 `POST /api/agent/chat/stream`，JSON `/api/agent/chat` 标注集成测专用
- [ ] **Step 3: Commit**

```bash
git add todo.md docs/CR-AGENT-INTEGRATION-zh.md
git commit -m "docs: document agent chat SSE as primary UI path"
```

---

## Spec 覆盖自检

| Spec § | Task |
|--------|------|
| SSE 契约 / 扩展 done | Task 1, 3 |
| stream + apiThinking | Task 2 |
| 保留 JSON chat | Task 2（不删 Handler） |
| UI live + 历史 reasoning | Task 4 |
| 集成测无 OpenAI | Task 1 |
| 文档 | Task 5 |
| Plan 不做 | — |
| 503 无 key | Task 3 |

## 易错提醒

- `make test` 前先 `make stop`（Mill 锁）
- `pendingProvider` 必须在 `complete()` 时求值，不能 `open()` 时快照
- 流式 `Agent` 与阻塞 `Agent` 分离，避免 `stream=false` 误用
