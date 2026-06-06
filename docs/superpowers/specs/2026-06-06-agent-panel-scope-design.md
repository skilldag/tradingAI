# 全站 Agent 浮层与 Scope 会话

**目标**：「与 AI 对话改稿」不跳转页面；全站呼出 Agent 浮层；按页面上下文自动切换会话；一策略一会话，策略与研究合并 scope。

**依赖**：[2026-06-04-agent-session-design.md](./2026-06-04-agent-session-design.md)、[2026-06-06-user-strategy-create-design.md](./2026-06-06-user-strategy-create-design.md)

---

## 决策

| 维度 | 选择 |
|------|------|
| UI | 方案 A：共享 `agent-panel.js`，`nav.js` 全站注入浮层 |
| 会话粒度 | 一策略一会话（`strategy:{id}`）；无策略上下文用 `global` |
| 策略 vs 研究 | 合并：研究页选中带 `strategyId` 的 Run → 同策略会话 |
| 工坊 / Plan | 仅控制台 Dock；浮层仅对话 Tab |
| 旧跳转 | 废弃 `/?strategyId=&dock=chat`；按钮改 `openAgentPanel()` |

---

## Scope 模型

`ChatSessionNode` 新增：

```scala
scopeKey: Option[String] = None  // Some("strategy:momentum_top10") | Some("global")
```

**SessionStore 扩展**

| 方法 | 行为 |
|------|------|
| `sessionForScope(key: String)` | 已有绑定则返回；否则 create + 写入 scopeKey |
| `activateScope(key: String)` | sessionForScope + 设 activeSessionId |

**迁移**：磁盘上 `scopeKey = None` 的 session，在首次 `activateScope("global")` 时若仅一条有 turns 则绑定 `global`，否则新建 global session。

---

## API

**POST `/api/agent/session/scope`**

```json
{ "scopeKey": "strategy:momentum_top10" }
```

```json
{
  "ok": true,
  "sessionId": "s_...",
  "scopeKey": "strategy:momentum_top10",
  "label": "...",
  "turns": [{ "role": "user|assistant", "content": "..." }]
}
```

**POST `/api/agent/chat`** — body 增加可选 `scopeKey`；若提供则先 `activateScope` 再 runTurn。

**GET `/api/agent/session`** — `sessions[]` 每项增加 `scopeKey`（可选）。

保留 `POST /api/agent/session/activate`（按 sessionId）供调试；研究页「打开当时对话」改为按 Run 的 `strategyId` 开浮层，不再跳 `/`。

---

## 上下文识别（前端）

```text
resolveScope():
  1. window.CrqAgentContext.scopeKey（页面显式注册，最高优先级）
  2. /strategy?id=xxx  → strategy:xxx
  3. /research + 选中 Run.strategyId → strategy:xxx
  4. 默认 → global
```

**策略页** `strategy.html`：

```javascript
window.CrqAgentContext = {
  scopeKey: `strategy:${strategyId}`,
  strategyTitle,
  hint: "我正在编辑策略「…」（id=…）。改稿前先 crquant_read_strategy_script；…"
};
```

**研究页** `selectRun(run)` 时更新 `CrqAgentContext`；无 `strategyId` → `global`。

**打开浮层**：`resolveScope()` → `POST session/scope` → 渲染 turns；composer 为空且为 strategy scope → 预填 hint（不自动发送）。

浮层已打开时 context 变化（换策略、换 Run）→ 自动 re-scope 并刷新 thread。

---

## UI 架构

```text
nav.js
  ├─ 顶栏「AI」按钮
  ├─ 快捷键 /、⌘K（非 INPUT/TEXTAREA）
  └─ 加载 agent-panel.css + agent-panel.js

agent-panel.js（从 index.html 抽取 chat 逻辑）
  ├─ backdrop + 右侧抽屉（桌面 420px）/ 底部 sheet（移动）
  ├─ 标题：策略 · {title} | 通用
  ├─ chatLog + composer + 新对话（scope 内 new = 清空当前 scope session turns，见易错点）
  └─ pending 条（复用现有 confirm 流程）

index.html
  └─ Dock 对话 Tab 调用同一 agent-panel 模块；工坊/Plan 留 Dock
```

**入口**

| 位置 | 行为 |
|------|------|
| 顶栏 AI / `/` / ⌘K | 全站 openAgentPanel |
| 策略页「与 AI 对话改稿」 | openAgentPanel()，不 location.href |
| 研究页 btnAgent | openAgentPanel() + scope 来自 Run.strategyId |

---

## 数据流

```text
用户点「AI」
  → resolveScope()
  → POST /api/agent/session/scope
  → 渲染 history + scope 标签
  → 用户发送
  → POST /api/agent/chat { message, scopeKey }
  → append assistant + pending JSON
  → 用户 confirm propose
  → dispatch crquant:strategy-updated { strategyId }
  → strategy.html 监听 → reload source（若当前 id 匹配）
```

---

## 文件清单

| 文件 | 变更 |
|------|------|
| `cragent/session/Models.scala` | ChatSessionNode + scopeKey |
| `cragent/session/SessionStore.scala` | sessionForScope, activateScope, 迁移 |
| `crquant/ui/AgentSessionHandler.scala` | POST /scope |
| `crquant/ui/AgentSessionJson.scala` | scope 字段 |
| `crquant/ui/AgentChatHandler.scala` | 可选 scopeKey |
| `crquant/resources/ui/assets/agent-panel.js` | 新建，抽取 chat |
| `crquant/resources/ui/assets/agent-panel.css` | 新建 |
| `crquant/resources/ui/assets/nav.js` | AI 按钮 + 加载 panel |
| `crquant/resources/ui/index.html` | Dock 复用 panel；删 strategyId 跳转 |
| `crquant/resources/ui/strategy.html` | CrqAgentContext + btnAiEdit |
| `crquant/resources/ui/research.html` | CrqAgentContext + btnAgent |
| `crquant/test/.../AgentScopeSessionIntegration.scala` | 单集成测 |

---

## 易错点

| 点 | 说明 |
|----|------|
| 「新对话」语义 | scope 模式下清空**当前 scope** session 的 turns，不新建 global 会话 |
| chat 缺 scopeKey | 前端每次 send 必带；避免 CLI 与 UI 抢 active 时串线 |
| 双 UI | 控制台开浮层时 collapse Dock，避免两套 composer |
| write 权限 | 与现有 propose 流程一致，不在此变更 |
| agentLink 快照 | Run 上 agentLink 保留只读；新 UI 不依赖 sessionId 快照 |
| 旧 URL | `/?strategyId=&dock=chat` 可保留兼容：进控制台后 openAgentPanel |

---

## 测试

单文件 `AgentScopeSessionIntegration`（temp session dir）：

1. `activateScope("strategy:a")` → sessionId1；写一条 turn
2. `activateScope("strategy:b")` → sessionId2 ≠ sessionId1
3. 再 `activateScope("strategy:a")` → 仍为 sessionId1，turns 含步骤 1
4. `activateScope("global")` → 独立 session

不依赖 OpenAI。

---

## 非目标

- 一策略多会话 / 会话列表 UI
- 浮层内工坊、Plan Tab
- SSE 流式（沿用现有非流式 chat）
- 按 research runId 单独 scope
