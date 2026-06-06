# Spec: insight-markdown-preview

## 入口

深度解读 Tab 三个 textarea（`#insightBrief`、`#insightRunNote`、`#insightVersionBrief`）右上角悬浮 ⛶，`title="全屏预览"`。

## 全屏 Overlay

- `z-index: 310`；`body.md-fullscreen-open` 禁滚动
- 默认预览模式；工具栏 `[预览 | 编辑]` + 关闭
- 关闭：✕、Esc；不点遮罩关闭
- 关闭时写回原 textarea 并 dispatch `input` 触发 autosave

## 只读

历史版本只读时：可预览，编辑 toggle disabled/hidden。

## run 切换

归因换 run 时若 overlay 打开则强制关闭。

## API

```javascript
CrqMarkdownFullscreen.bind(textarea, { title, readOnly });
CrqMarkdownFullscreen.setReadOnly(textarea, readOnly);
CrqMarkdownFullscreen.closeAll();
```
