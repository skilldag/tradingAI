# Quant Shell（Agent + UI 统一入口）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 以 `mill crquant.runMain examples.CrquantUi` 为唯一产品入口；抽出 `QuantActions` + `PendingStore`；写盘经 UI 确认；P1 内嵌 `cr-agent.core` 与底部聊天。

**Architecture:** `LocalUiServer` 只做 HTTP；`crquant.actions` 承载业务与子进程；`PendingStore` 内存队列；Agent Tool 只调 Actions。crquant `moduleDeps` 引用 sibling `~/source/cr-agent/core`（Scala 3.8.3）。

**Tech Stack:** Scala 3.8.3, Mill 1.1.2, JDK HttpServer, munit, cr-agent.core（circe, sttp）

**Spec:** [docs/superpowers/specs/2026-06-06-quant-shell-agent-design.md](../specs/2026-06-06-quant-shell-agent-design.md)

**Prerequisite:** `~/source/cr-agent` 与 crquant 同级可访问（`../../cr-agent` 从 repo 根）。

---

## File map

| 文件 | 职责 |
|------|------|
| `crquant/src/crquant/actions/PendingAction.scala` | pending DTO + Kind 枚举 |
| `crquant/src/crquant/actions/PendingStore.scala` | 增删查、过期、上限 5 |
| `crquant/src/crquant/actions/ActionResult.scala` | `(ok, output)` / pending 响应 |
| `crquant/src/crquant/actions/QuantActions.scala` | 所有 execute / propose / pool_status |
| `crquant/src/crquant/ui/UiJson.scala` | `esc`, `field` 从 LocalUiServer 抽出 |
| `crquant/src/crquant/ui/UiBackend.scala` | stateJson + 调 QuantActions |
| `crquant/src/crquant/ui/LocalUiServer.scala` | 注册 pending/confirm/reject/agent 路由 |
| `crquant/resources/ui/index.html` | pending 黄条、写操作流、UC0、底部聊天 |
| `crquant/test/.../QuantActionsPoolStatusIntegration.scala` | 集成测 pool_status |
| `crquant/test/.../PendingConfirmIntegration.scala` | propose + confirm watchlist |
| `crquant/test/.../QuantActionsScanPendingIntegration.scala` | scan pending（轻量 qfq fixture） |
| `~/source/cr-agent/build.mill` | scalaVersion 3.8.3 |
| `build.mill` | `import $file` + `moduleDeps` |
| `crquant/src/crquant/agent/CrquantTools.scala` | 7 个 Tool（P1） |
| `crquant/src/crquant/agent/QuantShellAgent.scala` | Agent 封装（P1） |
| `docs/UI-USE-CASES-zh.md` | UC0 壳内 |
| `docs/CR-AGENT-INTEGRATION-zh.md` | 库集成主路径 |
| `README.md` | 产品入口 |

---

## Task 1: PendingAction + PendingStore

**Files:**
- Create: `crquant/src/crquant/actions/PendingAction.scala`
- Create: `crquant/src/crquant/actions/PendingStore.scala`
- Test: `crquant/test/src/crquant/actions/PendingStoreIntegration.scala`

- [ ] **Step 1: PendingAction.scala**

```scala
package crquant.actions

import java.time.Instant

enum PendingKind:
  case InitPool, SaveWatchlist, FetchQfq, Scan

final case class PendingAction(
    id: String,
    kind: PendingKind,
    summary: String,
    payload: Map[String, String],
    createdAt: Instant = Instant.now(),
)
```

- [ ] **Step 2: 失败测试（单函数）**

```scala
package crquant.actions

import munit.FunSuite

class PendingStoreIntegration extends FunSuite:
  test("add list confirm removes pending"):
    val store = new PendingStore()
    val p = store.add(PendingKind.SaveWatchlist, "写 watchlist", Map("lines" -> "000001\n600519"))
    assertEquals(store.list().map(_.id), Seq(p.id))
    store.remove(p.id)
    assertEquals(store.list().size, 0)
```

- [ ] **Step 3: PendingStore.scala**

```scala
package crquant.actions

import java.time.{Duration, Instant}
import java.util.UUID
import scala.collection.mutable

final class PendingStore(maxSize: Int = 5, ttl: Duration = Duration.ofMinutes(30)):
  private val items = mutable.LinkedHashMap.empty[String, PendingAction]

  def add(kind: PendingKind, summary: String, payload: Map[String, String]): PendingAction =
    expireOld()
    if items.size >= maxSize then items.remove(items.head._1)
    val p = PendingAction(UUID.randomUUID().toString.take(8), kind, summary, payload)
    items(p.id) = p
    p

  def get(id: String): Option[PendingAction] =
    expireOld(); items.get(id)

  def remove(id: String): Boolean = items.remove(id).isDefined

  def list(): List[PendingAction] =
    expireOld(); items.values.toList

  private def expireOld(): Unit =
    val cutoff = Instant.now().minus(ttl)
    items.filterInPlace((_, p) => p.createdAt.isAfter(cutoff))
```

- [ ] **Step 4:** `mill crquant.test` → `PendingStoreIntegration` 通过

---

## Task 2: QuantActions（从 UiBackend 迁移）

**Files:**
- Create: `crquant/src/crquant/actions/ActionResult.scala`
- Create: `crquant/src/crquant/actions/QuantActions.scala`
- Test: `crquant/test/src/crquant/actions/QuantActionsPoolStatusIntegration.scala`

- [ ] **Step 1: ActionResult.scala**

```scala
package crquant.actions

final case class ActionResult(ok: Boolean, output: String)

object ActionResult:
  def pending(id: String, summary: String): ActionResult =
    ActionResult(ok = true, output = s"PENDING:$id:$summary")
```

- [ ] **Step 2: pool_status 失败测试**

```scala
package crquant.actions

import munit.FunSuite
import java.nio.file.{Files, Path}

class QuantActionsPoolStatusIntegration extends FunSuite:
  test("pool status lists symbols and hasQfq flags"):
    val root = Files.createTempDirectory("crq-shell")
    val uni = root.resolve("data/universe")
    Files.createDirectories(uni)
    Files.writeString(uni.resolve("watchlist.txt"), "000001\n600519\n")
    Files.createDirectories(root.resolve("data/daily/qfq"))
    Files.writeString(root.resolve("data/daily/qfq/000001.csv"), "date,open\n")
    val json = QuantActions.poolStatusJson(root)
    assert(json.contains(""""symbol":"000001""""))
    assert(json.contains(""""hasQfq":true"""))
    assert(json.contains(""""hasQfq":false""") || json.contains("600519"))
```

- [ ] **Step 3: QuantActions.scala**（迁移 `LocalUiServer` 内 `initPool`/`readWatchlist`/`runMill`/`runProcess`/`scanArgs`/`latestSelectionJson` 逻辑）

核心 API：

```scala
package crquant.actions

import java.nio.file.{Files, Path, StandardCopyOption}
import scala.io.Source
import scala.util.Using

final class QuantActions(root: Path, store: PendingStore):

  def poolStatusJson: String = QuantActions.poolStatusJson(root)

  def propose(kind: PendingKind, payload: Map[String, String], summary: String): PendingAction =
    store.add(kind, summary, payload)

  def executePending(id: String): ActionResult =
    store.get(id) match
      case None => ActionResult(false, s"unknown pending: $id")
      case Some(p) =>
        val r = p.kind match
          case PendingKind.InitPool       => QuantActions.initPool(root)
          case PendingKind.SaveWatchlist  => QuantActions.saveWatchlist(root, p.payload("lines"))
          case PendingKind.FetchQfq       => QuantActions.fetchQfq(root, p.payload("symbol"))
          case PendingKind.Scan           =>
            val topK = p.payload.getOrElse("topK", "5").toInt
            val asOf = p.payload.getOrElse("asOf", "")
            QuantActions.runScan(root, topK, asOf)
        store.remove(id)
        r

  def runImmediate(action: String, topK: Int, symbol: String, asOf: String): ActionResult =
    action match
      case "portfolio_backtest" | "backtest" =>
        QuantActions.runMill(root, Seq("crquant.runMain", "examples.StockSelectionBacktest", topK.toString))
      case "single_backtest" | "mybacktest" =>
        QuantActions.runMill(root, Seq("crquant.runMain", "examples.MyCsvBacktest", symbol))
      case other => ActionResult(false, s"unknown immediate action: $other")

object QuantActions:
  // poolStatusJson, initPool, saveWatchlist, fetchQfq, runScan, runMill, runProcess, readWatchlist
  // 实现与现 UiBackend 相同，saveWatchlist 写 data/universe/watchlist.txt
```

`initPool` 行为保持：仅当 dest 不存在且 template 存在时 copy。

- [ ] **Step 4:** `mill crquant.test` → `QuantActionsPoolStatusIntegration` 通过

---

## Task 3: Pending confirm + scan 集成测

**Files:**
- Test: `crquant/test/src/crquant/actions/PendingConfirmIntegration.scala`
- Test: `crquant/test/src/crquant/actions/QuantActionsScanPendingIntegration.scala`

- [ ] **Step 1: PendingConfirmIntegration**

```scala
test("confirm save_watchlist writes file"):
  val root = Files.createTempDirectory("crq-pend")
  val store = new PendingStore()
  val qa = new QuantActions(root, store)
  val p = qa.propose(PendingKind.SaveWatchlist, Map("lines" -> "000001\n600519"), "写 watchlist")
  assert(!Files.exists(root.resolve("data/universe/watchlist.txt")))
  val r = qa.executePending(p.id)
  assert(r.ok)
  assert(Files.readString(root.resolve("data/universe/watchlist.txt")).contains("000001"))
```

- [ ] **Step 2: QuantActionsScanPendingIntegration**

在 temp root 准备：`watchlist.txt`（2 码）、两只最小 qfq csv（≥21 行 OHLC，可参考 `MomentumFactorSpec` 造数据），`propose Scan` 后 universe 目录无 `selection_*.csv`；`executePending` 后存在 `selection_*.csv`。

- [ ] **Step 3:** `mill crquant.test` 全绿

---

## Task 4: UiBackend 重构 + HTTP pending API

**Files:**
- Create: `crquant/src/crquant/ui/UiJson.scala`
- Create: `crquant/src/crquant/ui/UiBackend.scala`
- Modify: `crquant/src/crquant/ui/LocalUiServer.scala`

- [ ] **Step 1: UiJson.scala** — 移入 `esc`, `field`

- [ ] **Step 2: UiBackend.scala**

```scala
package crquant.ui

import crquant.actions.*
import java.nio.file.Path

object UiBackend:
  private val store = new PendingStore()

  def actions(root: Path): QuantActions = new QuantActions(root, store)

  def stateJson(root: Path): String =
    val pending = store.list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
    // pool + latestSelection 同现逻辑，增 pending 字段：
    s"""{...,"pending":[${pending.mkString(",")}],"pendingCount":${pending.size}}"""

  def runAction(root: Path, body: String): String =
    val action = UiJson.field(body, "action").getOrElse("")
    val qa = actions(root)
    val topK = UiJson.field(body, "topK").flatMap(_.toIntOption).getOrElse(5)
    val symbol = UiJson.field(body, "symbol").getOrElse("000001")
    val asOf = UiJson.field(body, "asOf").getOrElse("")
    action match
      case "init_pool" =>
        val p = qa.propose(PendingKind.InitPool, Map.empty, "初始化股票池")
        pendingJson(p)
      case "fetch" =>
        val p = qa.propose(PendingKind.FetchQfq, Map("symbol" -> symbol), s"拉取 $symbol qfq")
        pendingJson(p)
      case "scan" =>
        val p = qa.propose(PendingKind.Scan, Map("topK" -> topK.toString, "asOf" -> asOf), s"选股 Top$topK")
        pendingJson(p)
      case "backtest" | "mybacktest" =>
        val r = qa.runImmediate(action, topK, symbol, asOf)
        resultJson(r)
      case other => resultJson(ActionResult(false, s"未知 action: $other"))

  def confirm(root: Path, pendingId: String): String =
    val r = actions(root).executePending(pendingId)
    resultJson(r)

  def reject(pendingId: String): String =
    val ok = store.remove(pendingId)
    s"""{"ok":$ok}"""

  def pendingJson: String =
    val items = store.list().map(p => s"""{"id":"${UiJson.esc(p.id)}","summary":"${UiJson.esc(p.summary)}"}""")
    s"""{"items":[${items.mkString(",")}]}"""
```

- [ ] **Step 3: LocalUiServer** 增加路由

```scala
server.createContext("/api/pending", new PendingListHandler())
server.createContext("/api/confirm", new ConfirmHandler(root))
server.createContext("/api/reject", new RejectHandler())
```

`ConfirmHandler` POST body `{"pendingId":"..."}` → `UiBackend.confirm`。

- [ ] **Step 4:** `mill crquant.compile` 通过；手动 `mill crquant.runMain examples.CrquantUi`，点「初始化」应返回 pending 而非立即写盘（确认后才写入）

---

## Task 5: UI — pending 黄条 + 写操作流

**Files:**
- Modify: `crquant/resources/ui/index.html`

- [ ] **Step 1:** 在 `#flow` 下增加 `<div id="pendingBar" hidden>`，含列表 + 每只 pending 的确认/拒绝按钮

- [ ] **Step 2:** `renderState` 读取 `s.pending`，显示黄条

- [ ] **Step 3:** 修改 `run()`：若 `res.pendingId` 存在，日志写「待确认: …」，不调 complete；刷新 pending

```javascript
async function confirmPending(id) {
  setBusy(true);
  try {
    const res = await api("/api/confirm", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ pendingId: id }) });
    $("logPre").textContent = (res.ok ? "[完成]\n" : "[失败]\n") + res.output;
    await refresh();
  } finally { setBusy(false); }
}
```

- [ ] **Step 4:** `runAction` JSON 响应约定：`init_pool`/`fetch`/`scan` 返回 `{"ok":true,"pending":true,"pendingId":"...","summary":"..."}`（在 `UiBackend.pendingJson` 实现）

- [ ] **Step 5:** 浏览器走一遍：init_pool → 确认 → watchlist 出现；fetch 仍 pending（可不真拉外网，只测 confirm 调起脚本返回）

---

## Task 6: cr-agent Scala 3.8.3 + crquant moduleDeps

**Files:**
- Modify: `~/source/cr-agent/build.mill`（`def scalaVersion = "3.8.3"` 在 `CrAgentScalaModule`）
- Modify: `build.mill`

- [ ] **Step 1:** cr-agent `build.mill` 改版本

- [ ] **Step 2:** crquant 根 `build.mill`

```scala
import $file.`../../cr-agent/build.mill` as cragentBuild

object crquant extends ScalaModule:
  def scalaVersion = "3.8.3"
  def moduleDeps = Seq(cragentBuild.core)
  // mvnDeps 保持 breeze
```

若路径不同，用环境变量文档说明：克隆到 `~/source/cr-agent`。

- [ ] **Step 3:** `cd ~/source/cr-agent && ./mill core.compile`

- [ ] **Step 4:** `cd ~/source/quant/crquant && mill crquant.compile`（应解析 cragent 类）

---

## Task 7: CrquantTools + QuantShellAgent

**Files:**
- Create: `crquant/src/crquant/agent/CrquantTools.scala`
- Create: `crquant/src/crquant/agent/QuantShellAgent.scala`

- [ ] **Step 1: CrquantTools.scala** — 每个 Tool `execute` 调 `QuantActions` / `propose`；`crquant_pool_status` 返回 `poolStatusJson`；propose 类返回 `ExecutionResult(success=true, output=s"PENDING:${p.id} ${p.summary}")`

- [ ] **Step 2: register 工厂**

```scala
object CrquantTools:
  def register(registry: ToolRegistry, qa: QuantActions): Unit =
    registry.register(new PoolStatusTool(qa))
    // ... 其余 6 个
```

- [ ] **Step 3: QuantShellAgent.scala**

```scala
final class QuantShellAgent(qa: QuantActions)(using ExecutionContext):
  private val registry = new ToolRegistry()
  CrquantTools.register(registry, qa)
  private val config = AgentConfig(
    apiKey = EnvLoader.load().getOrElse("CR_AGENT_API_KEY", ""),
    stream = false,
    maxThinkingSteps = 15,
  )
  private val client = new OpenAIClient(config)
  private val agent = new Agent(config, client, registry)

  def isConfigured: Boolean = config.apiKey.nonEmpty

  def chat(userMessage: String): scala.concurrent.Future[(String, List[PendingAction])] =
    agent.run(SystemPrompt, userMessage).map { reply =>
      (reply, qa.pendingStore.list()) // 暴露 store：QuantActions 增加 def pendingSnapshot
    }
```

`SystemPrompt` 常量写入同文件（spec §4 三条规则 + CRQUANT_ROOT 说明）。

`QuantActions` 需 `def pendingList: List[PendingAction] = store.list()` 或传入 store 引用。

- [ ] **Step 4:** `mill crquant.compile`

---

## Task 8: `/api/agent/chat` + UC0 + 底部聊天

**Files:**
- Modify: `crquant/src/crquant/ui/LocalUiServer.scala`
- Modify: `crquant/resources/ui/index.html`

- [ ] **Step 1: AgentChatHandler**

```scala
// POST /api/agent/chat
if !QuantShellAgent(...).isConfigured then respond 503 """{"error":"未配置 CR_AGENT_API_KEY"}"""
else
  val msg = UiJson.field(body, "message").getOrElse("")
  val (reply, _) = Await.result(agent.chat(msg), Duration(300, SECONDS))
  respond 200 with reply + pending list json
```

使用 `scala.concurrent.ExecutionContext.global`；`stream = false` 简化一期。

- [ ] **Step 2: index.html** — 新增 UC0 折叠块（链 `docs/CR-AGENT-INTEGRATION-zh.md`）；底部 `<section id="chatPanel">` + textarea + 发送；`POST /api/agent/chat`

- [ ] **Step 3:** 聊天返回后 `refresh()` 更新 pending 黄条

- [ ] **Step 4:** 无 API Key 时发送聊天 → 日志显示 503 文案；UC1 按钮仍可用

---

## Task 9: 文档

**Files:**
- Modify: `docs/UI-USE-CASES-zh.md`
- Modify: `docs/CR-AGENT-INTEGRATION-zh.md`
- Modify: `README.md`

- [ ] **Step 1:** UC0 改为壳内 Agent；写操作「pending → 确认」

- [ ] **Step 2:** 集成文档主路径改为 `cr-agent.core` + Tool 表；删除「必须双进程 HTTP」为主方案

- [ ] **Step 3:** README 增加「产品入口：`./scripts/crquant-ui.sh`」

---

## Task 10: 全量验证

- [ ] **Step 1:** `mill crquant.test` 全部通过

- [ ] **Step 2:** `mill crquant.runMain examples.CrquantUi` — UC1 pending→confirm；UC2 scan pending→confirm；聊天（有 Key 时）能调 `pool_status`

---

## Spec coverage（self-review）

| Spec § | Task |
|--------|------|
| QuantActions 分类 | Task 2, 4 |
| Pending 30min/5/busy | Task 1, 4（busy 沿用 UI `setBusy`） |
| API pending/confirm/reject | Task 4 |
| UI 用例优先 + 黄条 + 聊天 | Task 5, 8 |
| Agent Tools | Task 7 |
| cr-agent.core 依赖 | Task 6 |
| 测试三文件 | Task 1–3 |
| 文档 | Task 9 |
| P2 SSE/进度 | 不在本 plan |

---

## 易错（实现时对照）

- `POST /api/run` 的 `backtest` 仍用 action 名 `backtest`（映射到 `portfolio_backtest`）
- `executePending` 里 `InitPool`：若 dest 已存在，保持现逻辑返回「已存在」仍算 ok
- Agent 的 `AgentConfig.fromEnv()` 会 `require(apiKey)` — **禁止**在无 key 时调用；用 `AgentConfig(apiKey = ...)` 手动构造
- scan 集成测数据行数需满足 `MomentumFactor(20)` 最少 21 根 bar
