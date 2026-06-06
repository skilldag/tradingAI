# Proposal: Agent 底部 Dock（方案 D）

## 问题

- Agent 聊天与 Plan 目标框分散在页面顶部（`planGoal`）与最底部（`chatPanel`），需长距离滚动才能输入。
- `chatLog` 仅 120px，难以查看回复。

## 目标

- 底部 **固定** Composer，收起时始终在视口内；展开时上滑面板（~40vh）显示对话历史。
- **单一** `composer`：标签切换「快速对话」/「Plan」。
- UC0 仅保留计划表与确认按钮；生成计划从 Dock 触发。
- 不改后端 API。

## 非目标

- SSE 流式、多轮消息气泡样式（二期）。
