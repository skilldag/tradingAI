# Proposal: feat-insight-markdown-preview

## 为什么

深度解读 Tab 三个 Markdown 字段（策略总述、本版实验归因、本版说明）只有 textarea，粘贴 DeepSeek 分析后无法查看渲染效果。

## 做什么

- 每个 textarea 右上角 ⛶ 进入全屏
- 默认只读 Markdown 预览，可切换编辑
- 关闭后 sync 回原字段并触发 autosave
- 共享 `CrqMarkdownFullscreen` 模块 + vendored `marked` / `DOMPurify`

## 设计文档

`docs/superpowers/specs/2026-06-06-insight-markdown-preview-design.md`
