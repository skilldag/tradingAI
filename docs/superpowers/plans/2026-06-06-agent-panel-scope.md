# Agent Panel Scope Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 全站 Agent 浮层不跳转；按 `strategy:{id}` / `global` scope 自动切换会话；策略改稿与研究共用策略会话。

**Architecture:** `SessionStore` 扩展 scopeKey + get-or-create；HTTP `/api/agent/session/scope`；`agent-panel.js` 从 index 抽取 chat/stream 逻辑，由 `nav.js` 全站注入；各页注册 `CrqAgentContext`。

**Tech Stack:** Scala 3 / Mill / cragentSession / munit 集成测 / 原生 JS UI

**Spec:** [2026-06-06-agent-panel-scope-design.md](../specs/2026-06-06-agent-panel-scope-design.md) · OpenSpec `feat-agent-panel-scope`

---

## 文件清单

| 操作 | 路径 |
|------|------|
| 修改 | `cragent/session/src/cragent/session/Models.scala` |
| 修改 | `cragent/session/src/cragent/session/SessionStore.scala` |
| 创建 | `cragent/session/test/src/cragent/session/SessionStoreScopeIntegration.scala` |
| 修改 | `crquant/src/crquant/ui/AgentSessionJson.scala` |
| 修改 | `crquant/src/crquant/ui/AgentSessionHandler.scala` |
| 修改 | `crquant/src/crquant/ui/AgentChatHandler.scala` |
| 修改 | `crquant/src/crquant/ui/LocalUiServer.scala` |
| 创建 | `crquant/test/src/crquant/ui/AgentScopeSessionIntegration.scala` |
| 创建 | `crquant/resources/ui/assets/agent-panel.js` |
| 创建 | `crquant/resources/ui/assets/agent-panel.css` |
| 修改 | `crquant/resources/ui/assets/nav.js` |
| 修改 | `crquant/resources/ui/index.html` |
| 修改 | `crquant/resources/ui/strategy.html` |
| 修改 | `crquant/resources/ui/research.html` |

---

### Task 1: ChatSessionNode.scopeKey

**Files:** `cragent/session/src/cragent/session/Models.scala`

- [ ] **Step 1:** 在 `ChatSessionNode` 增加 `scopeKey: Option[String] = None`（circe 自动 derive）
- [ ] **Step 2:** 在 `SessionListEntry` 增加 `scopeKey: Option[String] = None`

```scala
final case class ChatSessionNode(
    id: String,
    label: String = "",
    summary: String = "",
    scopeKey: Option[String] = None,
    // ... 其余不变
)

final case class SessionListEntry(
    id: String,
    label: String = "",
    summaryPreview: String = "",
    updatedAt: Long = 0L,
    active: Boolean = false,
    scopeKey: Option[String] = None,
)
```

- [ ] **Step 3:** 编译

```bash
mill cragentSession.compile
```

---

### Task 2: SessionStore scope 方法 + 集成测

**Files:** `SessionStore.scala`, `SessionStoreScopeIntegration.scala`

- [ ] **Step 1:** 写失败集成测

```scala
package cragent.session

import cragent.message.ChatMessage
import org.scalatest.funsuite.AnyFunSuite
import java.nio.file.Files

class SessionStoreScopeIntegration extends AnyFunSuite:

  test("activateScope isolates and reuses sessions per scopeKey") {
    val dir = Files.createTempDirectory("cr-agent-scope")
    try
      val store = new SessionStore(dir.toString)
      store.activateScope("strategy:a")
      val idA = store.activeSession.id
      store.appendTurns(List(ChatMessage("user", "edit a")))

      store.activateScope("strategy:b")
      val idB = store.activeSession.id
      assert(idB != idA)

      store.activateScope("strategy:a")
      assert(store.activeSession.id == idA)
      assert(store.activeSession.turns.exists(_.content == "edit a"))

      store.activateScope("global")
      assert(store.activeSession.id != idA)
      assert(store.activeSession.id != idB)
    finally
      Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(Files.deleteIfExists(_))
  }
```

- [ ] **Step 2:** 实现 `sessionForScope` / `activateScope`

```scala
def sessionForScope(key: String): ChatSessionNode =
  tree.sessions.find(_.scopeKey.contains(key)) match
    case Some(s) => s
    case None    =>
      adoptOrCreateScoped(key)

def activateScope(key: String): ChatSessionNode =
  val session = sessionForScope(key)
  tree = tree.copy(activeSessionId = session.id)
  save()
  session

private def adoptOrCreateScoped(key: String): ChatSessionNode =
  if key == "global" then adoptLegacyGlobal().getOrElse(createScoped(key))
  else createScoped(key)

private def createScoped(key: String): ChatSessionNode =
  val id = s"s_${System.currentTimeMillis()}_${randomHex(3)}"
  val node = ChatSessionNode(id = id, scopeKey = Some(key))
  tree = tree.copy(sessions = tree.sessions :+ node, activeSessionId = id)
  node

private def adoptLegacyGlobal(): Option[ChatSessionNode] =
  val unscoped = tree.sessions.filter(s => s.scopeKey.isEmpty && s.turns.nonEmpty)
  if unscoped.size == 1 then
    val adopted = unscoped.head.copy(scopeKey = Some("global")).touch()
    updateActive(adopted)
    Some(adopted)
  else None
```

- [ ] **Step 3:** 实现 `resetScopeTurns(key: String)` — 找到 scope session，`copy(turns = Nil, label = "")` 并 save

- [ ] **Step 4:** `listSessions()` 映射时带上 `scopeKey = s.scopeKey`

- [ ] **Step 5:** 运行测试

```bash
mill cragentSession.test
```

Expected: PASS

---

### Task 3: Session HTTP API

**Files:** `AgentSessionJson.scala`, `AgentSessionHandler.scala`, `LocalUiServer.scala`, `AgentScopeSessionIntegration.scala`

- [ ] **Step 1:** `AgentSessionJson.scopeJson(store, key)` 返回 scope 激活结果

```scala
def scopeJson(store: SessionStore, key: String): String =
  val session = store.activateScope(key)
  val turns = session.turns.filter(t => t.role == "user" || t.role == "assistant")
  val turnJson = turns.map(turnJsonLine).mkString(",")
  s"""{"ok":true,"sessionId":"${esc(session.id)}","scopeKey":"${esc(key)}","label":"${esc(session.label)}","turns":[$turnJson]}"""
```

- [ ] **Step 2:** `sessionJson` 的 sessions 数组每项加 `"scopeKey":...`（None 则省略或 null）

- [ ] **Step 3:** `AgentSessionHandler` 增加路由

```scala
case "/api/agent/session/scope" =>
  // POST body { scopeKey }
case "/api/agent/session/reset" =>
  // POST body { scopeKey } → resetScopeTurns
```

- [ ] **Step 4:** `LocalUiServer` 注册上述 path（同 `AgentSessionHandler` 实例）

- [ ] **Step 5:** `AgentChatHandler` — 从 body 读 `scopeKey`，非空则 `store.activateScope(key)` 再 chat

- [ ] **Step 6:** `AgentScopeSessionIntegration.scala`（munit，单 test 函数，temp dir + scopeJson 断言）

```bash
mill crquant.test
```

---

### Task 4: agent-panel.js 核心

**Files:** 新建 `agent-panel.js`, `agent-panel.css`

- [ ] **Step 1:** 创建 CSS — `#crq-agent-backdrop`, `#crq-agent-panel`（fixed right 420px, z-index 60）

- [ ] **Step 2:** 从 `index.html` 抽取并泛化：
  - `renderChatLog`, `sendChat`（stream）, `setBusy`, pending refresh
  - `resolveScope()` — 读 `CrqAgentContext` + pathname 规则
  - `activateScope(scopeKey)` → POST `/api/agent/session/scope`
  - `openAgentPanel()` / `closeAgentPanel()`
  - 导出 `window.CrqAgentPanel = { open, close, resolveScope, activateScope, sendChat }`

- [ ] **Step 3:** 打开浮层流程

```javascript
async function openAgentPanel() {
  const scopeKey = resolveScope();
  await activateScope(scopeKey);
  // 预填 hint：strategy scope 且 composer 空
  document.getElementById("crq-agent-panel").classList.add("open");
  document.getElementById("crq-agent-backdrop").classList.add("open");
}
```

- [ ] **Step 4:** sendChat body 加 `scopeKey: currentScopeKey`

- [ ] **Step 5:** 「新对话」→ POST `/api/agent/session/reset` `{ scopeKey }`

- [ ] **Step 6:** pending 确认成功后

```javascript
window.dispatchEvent(new CustomEvent("crquant:strategy-updated", { detail: { strategyId } }));
```

---

### Task 5: nav.js 全站注入

**Files:** `nav.js`

- [ ] **Step 1:** 在 header 的 `app-nav-spacer` 前插入 AI 按钮

```javascript
`<button type="button" class="app-nav-ai" id="btnGlobalAi" title="AI 对话 (/">AI</button>`
```

- [ ] **Step 2:** 动态加载 CSS/JS

```javascript
["/assets/agent-panel.css", "/assets/agent-panel.js"].forEach(/* link/script */);
```

- [ ] **Step 3:** `btnGlobalAi.onclick = () => window.CrqAgentPanel?.open()`
- [ ] **Step 4:** 全局 keydown `/` 与 `⌘K`（跳过 INPUT/TEXTAREA）→ open

---

### Task 6: 各页面接入

**Files:** `strategy.html`, `research.html`, `index.html`

- [ ] **Step 1:** `strategy.html` — 加载后设置

```javascript
function syncAgentContext() {
  window.CrqAgentContext = {
    scopeKey: `strategy:${strategyId}`,
    strategyTitle: strategy?.strategy?.title || strategyId,
    hint: `我正在编辑策略「${...}」（id=${strategyId}）。请根据我的需求修改 .sc 脚本。\n改稿前先 crquant_read_strategy_script；完成后 crquant_validate_strategy_script 再 crquant_propose_strategy_script。`,
  };
}
```

- [ ] **Step 2:** `btnAiEdit.onclick = () => window.CrqAgentPanel.open()`

- [ ] **Step 3:** 监听 `crquant:strategy-updated`，id 匹配时 `loadStrategy()`

- [ ] **Step 4:** `research.html` — `selectRun(run)` 内更新 `CrqAgentContext`；`btnAgent` 改 openAgentPanel（去掉 `location.href="/"`）

- [ ] **Step 5:** `index.html` — Dock sendChat 改调 `CrqAgentPanel`（或共享内部函数）；删除 `location.href` 式改稿跳转；保留 `?strategyId=&dock=chat` → openAgentPanel 兼容

- [ ] **Step 6:** 控制台：开浮层时 `setDockExpanded(false)` 避免双 composer

---

### Task 7: 验证

- [ ] **Step 1:**

```bash
mill cragentSession.test crquant.test
```

- [ ] **Step 2:** 手动冒烟
  1. `/strategy?id=...` 点改稿 → 浮层开，不跳转
  2. 发一条消息 → 切另一策略 → 历史不同
  3. `/research` 选带 strategyId 的 Run → 同策略会话
  4. `/` 顶栏 AI → global scope

- [ ] **Step 3:** 勾选 `openspec/changes/feat-agent-panel-scope/tasks.md` 全部 `[x]`

---

## Plan 自检

| Spec 要求 | Task |
|-----------|------|
| scopeKey 模型 | Task 1–2 |
| POST /scope, chat scopeKey | Task 3 |
| 全站浮层 | Task 4–5 |
| 策略/研究/context | Task 6 |
| 集成测 | Task 2, 3 |
| strategy-updated | Task 4, 6 |
| 非目标（工坊/Plan 浮层） | 不实现 |
