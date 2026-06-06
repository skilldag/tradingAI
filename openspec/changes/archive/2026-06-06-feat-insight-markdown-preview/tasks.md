# Tasks: feat-insight-markdown-preview

## T1: 静态依赖
- [x] vendored `marked.min.js`、`dompurify.min.js`

## T2: 全屏预览模块
- [x] `markdown-fullscreen.js` + `markdown-fullscreen.css`
- [x] 单例 overlay、preview/edit toggle、Esc 关闭、DOMPurify sanitize

## T3: 页面集成
- [x] `strategy.html` 引入 CSS/JS
- [x] `strategy-insight.js` bind 三字段、只读态、run 切换关 overlay

## T4: 验证
- [x] 手动：预览渲染、编辑 sync、只读、Esc
