# 用户策略创建与 AI 改稿

**目标**：策略目录页支持「创建策略」；新建写入 B1 入门骨架（可编译、可回测、带中文注释）；策略详情支持对话让 AI 生成/修改 `.sc` 源码。

**依赖**：`StrategySourceStore`、`.sc` SDK、`ScriptTools` / pending 确认流、策略详情页。

---

## 1. 非目标（R1）

- 删除用户策略、策略版本历史、评论 Tab
- Agent 不经 pending 直接写盘
- 从内置模板克隆（用户选的是 B 空白创建）
- 用户策略的 `StrategySpec` 工坊编译（脚本为唯一执行真相源）

---

## 2. 信息架构

```text
/strategies              列表 + 「+ 创建策略」
/strategy?id={id}        详情五 Tab；源码 Tab 含「API 参考」「与 AI 对话改稿」
/?strategyId={id}        控制台 Dock 对话，自动注入当前策略上下文
```

内置策略与用户策略同列表展示；用户卡片带 `用户` tag。

---

## 3. 创建流程（B1）

1. 用户点「+ 创建策略」→ 弹层填 **名称**、**id**
2. `POST /api/strategies` body `{ "id", "title" }`
3. 服务端：校验 id → 写 `user-index.json` 元数据 → 复制 `_starter.sc` 到 `data/strategies/{id}.sc`
4. 302 或前端跳转 `/strategy?id={id}`，默认打开 **源码** Tab

### id 规则

- 正则：`^[a-z][a-z0-9_]{2,31}$`
- 不得与内置 id 冲突：`momentum_top10`、`momentum_sma`
- 不得与已有用户 id 重复

### 入门骨架 `_starter.sc`

路径：`crquant/resources/strategies/_starter.sc`（仅作 seed，不进目录列表）

要求：可 `ScalaScriptSession.validate`、可回测、中文注释说明 `initialize` / `handleBar` / D·M·T。

```scala
import crquant.sdk._

// crquant 策略脚本（.sc）
// ① initialize：pool / topK / lookback / rebalance / commission
// ② handleBar：每个交易日 bar；调仓日再交易
// 命名空间：D=数据  M=选股/下单  T=日志/绘图
// 完整范例：内置 momentum_top10；API：源码 Tab「API 参考」

object Strategy extends StrategyLifecycle:

  override def initialize(ctx: StrategyContext): Unit =
    ctx.params.pool = "watchlist"
    ctx.params.topK = 5
    ctx.params.lookback = 20
    ctx.params.rebalance = "monthly_first"
    ctx.config.commission = Commission.aShareDefault

  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
    if !D.isRebalanceDay(ctx) then return
    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
```

`SdkRegistry.apiDocJson` 的 `example` 仍指向 `momentum_top10.sc`（Agent 完整范例）；新增 `starter` 字段指向 `_starter.sc` 全文。

---

## 4. 存储

```text
data/strategies/
  user-index.json          # 用户策略元数据列表
  {id}.sc                  # 用户脚本（内置 id 亦可有用户副本）
  .meta.json               # 保留（hash 等，按需）
```

### `user-index.json`

```json
{
  "strategies": [
    {
      "id": "my_momentum",
      "title": "我的动量",
      "summary": "",
      "createdAt": "2026-06-06T12:00:00Z"
    }
  ]
}
```

### `UserStrategyStore`（新建）

| 方法 | 作用 |
|------|------|
| `list(dataRoot)` | 读 user-index |
| `get(dataRoot, id)` | 单条元数据 |
| `create(dataRoot, id, title)` | 写 index + starter.sc |
| `exists(dataRoot, id)` | 是否用户策略 |
| `toCatalogEntry(meta)` | 合成 `StrategyCatalogEntry`（spec 占位、tags=`用户`） |

### `StrategyCatalog.resolve(dataRoot, id)`

`builtin.get(id)` 或 `UserStrategyStore` 合成 entry；`listAll` = 内置 ++ 用户。

### `StrategySourceStore` 调整

- `knownIds(dataRoot)` = 内置 ∪ 用户 index
- `write`：id ∈ `knownIds` 方可写（替换仅 `BuiltinIds` 检查）
- `read`：用户 id 无 builtin 时只读 `data/strategies/{id}.sc`

---

## 5. HTTP API

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/strategies` | 内置 + 用户合并列表 |
| **POST** | **`/api/strategies`** | **创建用户策略** `{id, title}` |
| GET | `/api/strategies/sdk-api` | `SdkRegistry.apiDocJson` |
| GET/PUT | `/api/strategies/{id}/source` | 对用户 id 同样生效 |
| POST | `/api/strategies/{id}/run` | 对用户 id 同样生效 |

`StrategyHandler`：`POST ""` 路由在 `GET ""` 之前匹配。

创建成功响应：

```json
{"ok":true,"strategy":{"id":"my_momentum","title":"我的动量"}}
```

错误：`id` 非法 / 冲突 / 磁盘失败 → `ok:false` + `error`。

---

## 6. AI 生成与修改

沿用 **Script 工具链 + pending 确认**；扩展支持用户 id。

### Agent Tools（改 `ScriptTools.scala`）

| Tool | R1 变更 |
|------|---------|
| `crquant_script_api` | 响应含 `starter` 字段 |
| `crquant_read_strategy_script` | 描述改为「内置或用户 strategyId」；读前校验 `knownIds` |
| `crquant_validate_strategy_script` | 不变 |
| `crquant_propose_strategy_script` | 接受用户 id；写前校验 `knownIds` |
| **`crquant_propose_create_strategy`** | **新增**：`{id, title, source, summary}` → pending 一次性创建 index + 写 sc |

`crquant_propose_create_strategy` 校验：`id` 规则、source 须 validate 通过、id 尚不存在。

`PendingKind` 新增 `CreateUserStrategy`；`QuantActions.confirm` 调 `UserStrategyStore.create` 并 `write` source（create 可带初始 source，不单写 starter）。

### System prompt（`QuantShellAgent`）

第 5 条补充：

- 改稿前 `crquant_read_strategy_script(strategyId)`
- 覆盖已有脚本：`crquant_propose_strategy_script`
- **新建策略（含首版代码）**：`crquant_propose_create_strategy`
- 禁止只贴代码不 propose

### UI：策略页 → 对话

**源码 Tab** 增加：

| 控件 | 行为 |
|------|------|
| API 参考 | `GET /api/strategies/sdk-api` → 折叠展示 namespaces / lifecycle |
| 与 AI 对话改稿 | 跳转 `/?strategyId={id}&dock=chat`，预填 composer |

**控制台 `index.html`**：

- 解析 `strategyId` query → 首条 user message 注入上下文（不自动发送）：

```text
我正在编辑策略「{title}」（id={id}）。请根据我的需求修改 .sc 脚本。
改稿前先 read_strategy_script；完成后 validate 再 propose。
```

- `dock=chat` → 展开 Dock、切到对话 Tab

用户确认 pending 后：策略页若已打开则提示刷新源码；或监听 pending 完成事件 `location.reload`（R1 可简化为手动刷新 + toast）。

### AI 创建策略（不经 UI 表单）

用户可在对话中说「帮我创建一个 id 为 xxx 的动量策略」→ Agent 调 `crquant_propose_create_strategy` → UI 确认 → 出现在 `/strategies` 列表。

与 UI「+ 创建」并存：UI 走空白 B1；对话可走 AI 直接生成首版代码。

---

## 7. 策略详情对用户策略的差异

| 项 | 内置 | 用户 |
|----|------|------|
| 概要 Tab | 固定 summary + spec | title +「用户自建」说明；无 spec 块 |
| 源码 Tab | 同 | 同 + AI / API 入口 |
| 绩效 Tab | 同 | 同（script 驱动回测） |
| 深度解读 | 内置 Markdown | 空或单行提示用笔记（R1 可只读空） |
| 重置为模板 | 恢复 builtin `.sc` | 恢复 `_starter.sc` |

`StrategyRunner` / `StrategyBackend` 统一经 `StrategyCatalog.resolve`，不再仅 `get`。

---

## 8. 易错点

| 点 | 说明 |
|----|------|
| `write` 仍限 BuiltinIds | 须改为 `knownIds`，否则用户策略无法保存 |
| Agent 只输出代码块 | 必须走 propose；prompt 硬约束 |
| 创建未 validate 的 source | propose_create / propose_script 均须 compile 通过 |
| 用户策略无 entry | `runJson` 会 404；须 `resolve` |
| id 与内置冲突 | create 与 propose_create 双重校验 |

---

## 9. 测试

单集成测 `UserStrategyCreateIntegration`（temp dataRoot）：

1. `POST` 创建 → index + `.sc` 存在，内容为 starter
2. `GET list` 含用户条目
3. `PUT source` + `read` roundtrip
4. `StrategySourceStore.write` 对用户 id 成功
5. （可选）`propose_create` pending payload 结构断言

---

## 10. 文件清单

| 文件 | 变更 |
|------|------|
| `resources/strategies/_starter.sc` | 新建 |
| `script/UserStrategyStore.scala` | 新建 |
| `script/StrategySourceStore.scala` | knownIds、write/read |
| `workshop/StrategyCatalog.scala` | resolve、listAll |
| `ui/StrategyBackend.scala` | createJson、list 合并、resolve |
| `ui/StrategyHandler.scala` | POST、sdk-api |
| `actions/PendingAction.scala` | CreateUserStrategy |
| `actions/QuantActions.scala` | confirm 分支 |
| `actions/PendingStore.scala` | 序列化 |
| `agent/ScriptTools.scala` | 扩展 + propose_create |
| `agent/QuantShellAgent.scala` | prompt |
| `sdk/SdkRegistry.scala` | starter 字段 |
| `resources/ui/strategies.html` | 创建按钮 + 弹层 |
| `resources/ui/strategy.html` | API 参考、AI 对话、用户策略 UI |
| `resources/ui/index.html` | strategyId/dock query |
| `test/.../UserStrategyCreateIntegration.scala` | 新建 |
