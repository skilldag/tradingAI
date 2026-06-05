# 后台 qfq 数据下载服务 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 用 Tushare-only 后台任务替换同步脚本拉数：立即返回 `taskId`，批量 qfq 可取消/重试/通知，Phase B SSE，Phase C 任务持久化。

**Architecture:** 新建 `crquant.data.job`（`DataJobService` + `JobRunner` + `TushareQfqFetcher`）；UI 层只暴露 HTTP API 与 SSE；废弃 `DataDownloadService` 内存实现。不接入东财。

**Tech Stack:** Scala 3.8.3, Mill, `TushareProBarFetcher`, JDK HttpServer, munit 集成测

**Spec:** [2026-06-04-data-download-task-design.md](../specs/2026-06-04-data-download-task-design.md)

**任务追踪:** [T-1-DataJob.md](../../T-1-DataJob.md)

---

## 文件清单

| 阶段 | 操作 | 路径 |
|------|------|------|
| A | 创建 | `crquant/src/crquant/data/job/JobErrorKind.scala` |
| A | 创建 | `crquant/src/crquant/data/job/DataJob.scala` |
| A | 创建 | `crquant/src/crquant/data/job/QfqFetcher.scala` |
| A | 创建 | `crquant/src/crquant/data/job/TushareQfqFetcher.scala` |
| A | 创建 | `crquant/src/crquant/data/job/JobStore.scala` |
| A | 创建 | `crquant/src/crquant/data/job/NotificationHub.scala` |
| A | 创建 | `crquant/src/crquant/data/job/JobRunner.scala` |
| A | 创建 | `crquant/src/crquant/data/job/DataJobService.scala` |
| A | 删除 | `crquant/src/crquant/ui/DataDownloadService.scala` |
| A | 删除 | `crquant/src/crquant/ui/DataDownloadJob.scala` |
| A | 修改 | `crquant/src/crquant/ui/UiBackend.scala` |
| A | 修改 | `crquant/src/crquant/actions/QuantActions.scala` |
| A | 修改 | `crquant/src/crquant/ui/LocalUiServer.scala` |
| A | 修改 | `crquant/resources/ui/index.html` |
| A | 创建 | `crquant/test/src/crquant/data/job/DataJobServiceIntegration.scala` |
| A | 删除 | `crquant/test/src/crquant/ui/DataDownloadServiceIntegration.scala` |
| B | 创建 | `crquant/src/crquant/ui/DataJobStreamHandler.scala` |
| B | 修改 | `crquant/src/crquant/data/job/NotificationHub.scala` |
| B | 修改 | `index.html` |
| C | 修改 | `JobStore.scala` |
| C | 修改 | `LocalUiServer.scala`, `UiBackend.scala` |

---

## Phase A — 可靠性 + Tushare-only

### Task 1: 任务模型与错误分类

**Files:**
- Create: `crquant/src/crquant/data/job/JobErrorKind.scala`
- Create: `crquant/src/crquant/data/job/DataJob.scala`

- [ ] **Step 1: 实现 `JobErrorKind`**

```scala
package crquant.data.job

enum JobErrorKind:
  case NoToken, TusharePoints, Network, EmptyData, Cancelled, Unknown

object JobErrorKind:
  def classify(msg: String): JobErrorKind =
    val m = msg.toLowerCase
    if m.contains("tushare_token") || m.contains("tu_token") then NoToken
    else if m.contains("积分") || m.contains("权限") || m.contains("permission") then TusharePoints
    else if m.contains("timeout") || m.contains("connection") || m.contains("网络") then Network
    else if m.contains("no bars") || m.contains("empty") then EmptyData
    else Unknown
```

- [ ] **Step 2: 实现 `DataJob` / `SymbolTask` / `JobStatus`**

```scala
package crquant.data.job

enum JobStatus:
  case Running, Done, Failed, Cancelled

final case class SymbolTask(
    symbol: String,
    status: String, // pending|running|ok|failed|skipped
    error: Option[String] = None,
    errorKind: Option[JobErrorKind] = None
)

final case class DataJob(
    id: String,
    kind: String,
    status: JobStatus,
    symbols: Seq[String],
    symbolTasks: Seq[SymbolTask],
    ok: Int,
    failed: Int,
    startedAt: Long,
    finishedAt: Option[Long] = None,
    cancelRequested: Boolean = false
):
  def total: Int = symbols.size
  def completed: Int = symbolTasks.count(t => t.status == "ok" || t.status == "failed")
  def currentSymbol: String =
    symbolTasks.find(_.status == "running").map(_.symbol)
      .orElse(symbols.lift(completed).getOrElse(""))
```

- [ ] **Step 3: 编译**

```bash
mill crquant.compile
```

Expected: PASS

---

### Task 2: `QfqFetcher` + `TushareQfqFetcher`

**Files:**
- Create: `crquant/src/crquant/data/job/QfqFetcher.scala`
- Create: `crquant/src/crquant/data/job/TushareQfqFetcher.scala`

- [ ] **Step 1: Port 接口**

```scala
package crquant.data.job

import java.nio.file.Path

trait QfqFetcher:
  def name: String
  def fetch(symbol: String, startDate: String, endDate: String, dataRoot: Path): Either[String, Unit]
```

- [ ] **Step 2: Tushare 实现**

```scala
package crquant.data.job

import crquant.data.tushare.TushareProBarFetcher
import java.nio.file.Path

object TushareQfqFetcher extends QfqFetcher:
  def name: String = "tushare"
  def fetch(symbol: String, startDate: String, endDate: String, dataRoot: Path): Either[String, Unit] =
    try
      TushareProBarFetcher.fetchQfq(symbol, startDate, endDate, dataRoot = dataRoot)
      Right(())
    catch case e: Exception => Left(e.getMessage)
```

- [ ] **Step 3: 编译** — `mill crquant.compile` PASS

---

### Task 3: `JobStore` + `NotificationHub`

**Files:**
- Create: `crquant/src/crquant/data/job/JobStore.scala`
- Create: `crquant/src/crquant/data/job/NotificationHub.scala`

- [ ] **Step 1: JobStore（内存，单活跃 job）**

```scala
package crquant.data.job

import java.util.concurrent.atomic.AtomicReference

object JobStore:
  private val active = AtomicReference[Option[DataJob]](None)

  def get: Option[DataJob] = active.get()
  def set(job: DataJob): Unit = active.set(Some(job))
  def update(fn: DataJob => DataJob): Unit =
    active.updateAndGet(_.map(fn))
  def clearActive(): Unit = active.set(None)

  def requireRunning(id: String): Either[String, DataJob] =
    get match
      case None => Left("no active job")
      case Some(j) if j.id != id => Left("job id mismatch")
      case Some(j) if j.status != JobStatus.Running => Left("job not running")
      case Some(j) => Right(j)
```

- [ ] **Step 2: NotificationHub**

```scala
package crquant.data.job

import java.util.UUID
import scala.collection.mutable

final case class UiNotification(id: String, level: String, message: String, at: Long)

object NotificationHub:
  private val buf = mutable.ArrayDeque[UiNotification]()
  private val Max = 40

  def push(level: String, message: String): Unit = synchronized:
    buf += UiNotification(UUID.randomUUID().toString.take(8), level, message, System.currentTimeMillis())
    while buf.size > Max do buf.removeHead()

  def recent(n: Int = 15): Seq[UiNotification] = synchronized(buf.toArray.takeRight(n).reverse.toSeq)
```

- [ ] **Step 3: 编译** PASS

---

### Task 4: `JobRunner`（重试、取消、继续）

**Files:**
- Create: `crquant/src/crquant/data/job/JobRunner.scala`

- [ ] **Step 1: 写集成测（先失败）**

`crquant/test/src/crquant/data/job/DataJobServiceIntegration.scala` — 见 Task 6。

- [ ] **Step 2: 实现 Runner 核心**

```scala
package crquant.data.job

import java.nio.file.Path
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object JobRunner:
  private val Ymd = DateTimeFormatter.ofPattern("yyyyMMdd")
  private val MaxRetry = 2

  def run(
      jobId: String,
      root: Path,
      symbols: Seq[String],
      fetcher: QfqFetcher = TushareQfqFetcher
  ): Unit =
    val dataRoot = root.resolve("data")
    val start = "20200101"
    val end = LocalDate.now().format(Ymd)
    symbols.foreach { sym =>
      if cancelled(jobId) then markSkipped(jobId, sym); return
      markRunning(jobId, sym)
      val result = fetchWithRetry(fetcher, sym, start, end, dataRoot)
      result match
        case Right(_) =>
          patchSymbol(jobId, sym, "ok", None, None)
          NotificationHub.push("info", s"✓ $sym qfq 已写入")
        case Left(msg) =>
          val kind = JobErrorKind.classify(msg)
          patchSymbol(jobId, sym, "failed", Some(msg), Some(kind))
          NotificationHub.push("warn", s"✗ $sym — $msg")
      if cancelled(jobId) then finish(jobId, JobStatus.Cancelled); return
    }
    finishFromCounts(jobId)

  private def fetchWithRetry(fetcher: QfqFetcher, sym: String, start: String, end: String, dataRoot: Path): Either[String, Unit] =
    var last: Either[String, Unit] = Left("not started")
    var attempt = 0
    while attempt < MaxRetry do
      last = fetcher.fetch(sym, start, end, dataRoot)
      last match
        case Right(_) => return last
        case Left(msg) =>
          if JobErrorKind.classify(msg) != JobErrorKind.Network then return last
          attempt += 1
          if attempt < MaxRetry then Thread.sleep(2000L * attempt)
    last

  private def cancelled(jobId: String): Boolean =
    JobStore.get.exists(j => j.id == jobId && j.cancelRequested)

  // markRunning / patchSymbol / finish / finishFromCounts — 更新 JobStore + ok/failed 计数
```

实现 `markRunning`、`patchSymbol`、`finishFromCounts`：从 `symbolTasks` 重建 `ok`/`failed`，全部完成后 `status = Done`（有失败但 ok>0）或 `Failed`（ok==0）。

- [ ] **Step 3: 单线程 executor 在 `DataJobService` 提交 `JobRunner.run`**

---

### Task 5: `DataJobService` + UI 接线

**Files:**
- Create: `crquant/src/crquant/data/job/DataJobService.scala`
- Modify: `UiBackend.scala`, `QuantActions.scala`, `LocalUiServer.scala`
- Delete: `DataDownloadService.scala`, `DataDownloadJob.scala`

- [ ] **Step 1: DataJobService 对外 API**

```scala
package crquant.data.job

import crquant.actions.QuantActions
import crquant.data.tushare.TushareConfig
import crquant.ui.UiJson
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.Executors

object DataJobService:
  private val exec = Executors.newSingleThreadExecutor()
  private[crquant] var fetcherOverride: Option[QfqFetcher] = None

  def start(root: Path, symbols: Seq[String]): Either[String, String] =
    val syms = symbols.map(_.trim).filter(_.nonEmpty)
    if syms.isEmpty then return Left("股票列表为空")
    if JobStore.get.exists(_.status == JobStatus.Running) then return Left("已有下载任务进行中")
    try TushareConfig()
    catch case e: Exception => return Left(e.getMessage)
    val id = UUID.randomUUID().toString.take(8)
    val tasks = syms.map(s => SymbolTask(s, "pending"))
    JobStore.set(DataJob(id, "qfq_batch", JobStatus.Running, syms, tasks, 0, 0, System.currentTimeMillis()))
    NotificationHub.push("info", s"后台下载开始：${syms.size} 只 qfq（Tushare）")
    val fetcher = fetcherOverride.getOrElse(TushareQfqFetcher)
    exec.submit(() => JobRunner.run(id, root, syms, fetcher))
    Right(id)

  def startWatchlist(root: Path): Either[String, String] = start(root, QuantActions.readWatchlist(root))

  def cancel(id: String): Either[String, Unit] =
    JobStore.get match
      case None => Left("无活跃任务")
      case Some(j) if j.id != id => Left("任务 id 不匹配")
      case Some(j) if j.status != JobStatus.Running => Left("任务已结束")
      case Some(_) =>
        JobStore.update(_.copy(cancelRequested = true))
        NotificationHub.push("info", "已请求取消，当前票完成后停止")
        Right(())

  def jobJson: String = /* 同 spec，用 UiJson.esc */
  def notificationsJson: String = /* NotificationHub.recent */
```

- [ ] **Step 2: UiBackend 改用 `DataJobService`**

替换所有 `DataDownloadService` 引用；`startDownloadJson` / `stateJson` 不变。

- [ ] **Step 3: LocalUiServer 增加 cancel 路由**

```scala
server.createContext("/api/data/job/cancel", new DataJobCancelHandler(root))
// POST body: {"taskId":"..."}
```

- [ ] **Step 4: 删除 `DataDownloadService` / `DataDownloadJob`**

- [ ] **Step 5: index.html**

- 文案去掉东财；hint 仅 Tushare + `.env` `TU_TOKEN`
- 可选：增加「取消下载」按钮 → `POST /api/data/job/cancel`

---

### Task 6: 集成测

**Files:**
- Create: `crquant/test/src/crquant/data/job/DataJobServiceIntegration.scala`
- Delete: `crquant/test/src/crquant/ui/DataDownloadServiceIntegration.scala`

- [ ] **Step 1: 单测文件、单函数覆盖主路径**

```scala
package crquant.data.job

import munit.FunSuite
import java.nio.file.Files

class DataJobServiceIntegration extends FunSuite:

  override def beforeEach(context: BeforeEach): Unit =
    DataJobService.fetcherOverride = None
    JobStore.clearActive()

  test("batch job ok and partial fail with mock fetcher") {
    val root = Files.createTempDirectory("crq-job")
    var n = 0
    DataJobService.fetcherOverride = Some(new QfqFetcher:
      def name = "mock"
      def fetch(sym: String, start: String, end: String, dataRoot: java.nio.file.Path) =
        n += 1
        if sym == "600519" then Left("network timeout") else Right(())
    )
    val r = DataJobService.start(root, Seq("000001", "600519"))
    assert(r.isRight)
    val deadline = System.currentTimeMillis() + 8000
    var job: Option[DataJob] = None
    while System.currentTimeMillis() < deadline do
      job = JobStore.get
      if job.exists(j => j.status != JobStatus.Running) then
      else Thread.sleep(80)
    val j = job.get
    assertEquals(j.status, JobStatus.Done)
    assertEquals(j.ok, 1)
    assertEquals(j.failed, 1)
  }
```

- [ ] **Step 2: 运行**

```bash
mill crquant.test -i crquant.data.job.DataJobServiceIntegration
```

Expected: PASS

- [ ] **Step 3: 全量测试**

```bash
mill crquant.test
```

---

### Task 7: 清理东财产品路径

**Files:**
- Modify: `scripts/fetch-watchlist-qfq.sh`（顶部注释 legacy，默认仍可调 tushare 脚本或仅文档说明）
- Modify: `README.md` / `docs/USAGE-zh.md` 一句：UC1 用 UI 后台任务
- Modify: `todo.md` UC1 项

- [ ] **Step 1:** `fetch-watchlist-qfq.sh` 改为调用 `mill crquant.runMain examples.FetchTushareQfq` 或提示废弃，**删除东财分支**（与 spec 一致）

```bash
# 顶部
# LEGACY: 请用 Web UI「后台拉全部 qfq」或 DataJobService API
```

- [ ] **Step 2:** 不再从 `QuantActions` / UI 调用 `fetch-daily-curl.sh`（Task 5 已保证）

---

## Phase B — SSE 进度流

### Task 8: `NotificationHub` 订阅 + `DataJobStreamHandler`

**Files:**
- Create: `crquant/src/crquant/ui/DataJobStreamHandler.scala`
- Modify: `NotificationHub.scala`, `JobRunner.scala`, `LocalUiServer.scala`, `index.html`

- [ ] **Step 1: Runner 发事件**

在 `markRunning` / `patchSymbol` / `finish` 调用：

```scala
NotificationHub.emitSse(jobId, "symbol_started", s"""{"symbol":"$sym","index":$i}""")
```

`NotificationHub` 维护 `ConcurrentHashMap[taskId, OutputStream => Unit]` 或复制 `JdkSseStreamWriter` 轻量写法。

- [ ] **Step 2: `GET /api/data/job/stream?taskId=`**

参考 `AgentChatStreamHandler`：设置 `text/event-stream`，订阅 hub，客户端断开时 unsubscribe。

- [ ] **Step 3: UI `connectJobStream(taskId)`**

`fetch` SSE；`job_done` 时 `refresh()`；断线则 `setInterval(refresh, 30000)`。

- [ ] **Step 4: 手工验证**

启动 UI → 后台拉全部 → 通知区逐票更新，无需 2s 轮询。

---

## Phase C — 持久化

### Task 9: `data/jobs/*.json`

**Files:**
- Modify: `JobStore.scala`, `DataJobService.scala`, `UiBackend.scala`, `LocalUiServer.scala`

- [ ] **Step 1: 每次 `JobStore.update` 写 `data/jobs/{id}.json`**

- [ ] **Step 2: UI 启动 `loadRecent(5)`**，`Running` → `Interrupted`

- [ ] **Step 3: `GET /api/data/jobs` 返回摘要列表**

---

## Spec 覆盖自检

| Spec 要求 | Task |
|-----------|------|
| Tushare-only | 2, 7 |
| 单 worker / 拒绝并发 start | 5 |
| 单票失败继续 | 4 |
| 重试 NETWORK | 4 |
| 取消 | 4, 5 |
| API download / state | 5 |
| pending confirm 异步 | 5 |
| SSE | 8 |
| 持久化 | 9 |
| 集成测 mock | 6 |
| 无东财降级 | 7 |

---

## 样例（Phase A 完成后）

```bash
# .env
TU_TOKEN=你的token

mill crquant.runMain examples.CrquantUi 8765
# 浏览器 UC1 → ③ 后台拉全部 qfq
# 或
curl -X POST http://127.0.0.1:8765/api/data/download -H 'Content-Type: application/json' -d '{}'
curl http://127.0.0.1:8765/api/state
```
