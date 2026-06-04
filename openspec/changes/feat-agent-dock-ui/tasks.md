# Tasks: feat-agent-dock-ui

## T1: OpenSpec 与页面结构
- [x] 创建 change 目录与 proposal/design
- [x] 移除 `#chatPanel`、`#planGoal`；新增 `#agentDock` + `#appMain`

## T2: 样式与布局
- [x] fixed bottom dock、展开态、backdrop、`body` padding-bottom

## T3: 交互逻辑
- [x] 模式切换 chat/plan、展开收起、快捷键、Enter 发送
- [x] `setBusy` 不锁 composer；对接 `sendChat` / `startPlan`

## T4: 文档
- [x] 更新 `docs/UI-USE-CASES-zh.md` 一句 Dock 说明
