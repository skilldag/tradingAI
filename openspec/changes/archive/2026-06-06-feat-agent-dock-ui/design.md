# Design: Agent Dock（方案 D）

## 布局

```text
┌ appMain（可滚动，padding-bottom = dock 高度）────────┐
│ UC0–UC4、日志（无底部 chatPanel）                      │
└──────────────────────────────────────────────────────┘
┌ #agentDock fixed bottom, max-width 960px ────────────┐
│ 收起：标签 + composer(1行) + [发送/生成计划]          │
│ 展开：thread(max 35vh) + composer(2-4行) + [收起]    │
└──────────────────────────────────────────────────────┘
#agentDockBackdrop（展开时半透明，点击收起）
```

## 交互

| 操作 | 行为 |
|------|------|
| 点击 Dock 空白 / `composer` | `expanded` |
| `btnDockCollapse` / 点击 backdrop | `collapsed` |
| `/` 或 `Ctrl/Cmd+K` | 展开并 focus（输入框内不触发） |
| `Enter` | 发送（Plan 模式：生成计划） |
| `Shift+Enter` | 换行 |
| `localStorage.crquant_dock_expanded` | 记住展开状态 |

## setBusy

- 主区按钮照旧禁用；Dock 内仅 `btnDockSend` 在 busy 时禁用；`composer` 不禁用。

## UC0

- 移除 `#planGoal`；`startPlan()` 读 `#composer`。
- 移除 UC0「生成计划」按钮；Dock Plan 标签主按钮文案为「生成计划」。
