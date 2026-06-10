# Proposal: Agent 对话 UI（DeepSeek 风格）

## 问题

- 当前对话为单列左对齐文本（`你:` / `Agent:`），与 DeepSeek 等现代对话 UX 差距大。
- 长会话无法快速跳转到历史问题；`chatLog` 仅滚动条，无问题索引。
- 浮层与 Dock 各有一套渲染逻辑，样式与行为易漂移。

## 目标

- 用户消息右对齐气泡，助手左对齐气泡。
- 滚动区左侧问题导航轨：圆点对应 user 问题；桌面 hover 预览附近问题；点击 smooth scroll。
- 抽出 `CrqChatUi` 共享模块，浮层 + Dock 共用。
- 推理默认折叠，流式阶段临时展开（保持现有 SSE 契约）。

## 非目标

- 后端 API / session 模型变更
- Scroll spy（滚动联动高亮）
- Plan Tab SSE 或气泡改造
- 预览 assistant 回答内容
