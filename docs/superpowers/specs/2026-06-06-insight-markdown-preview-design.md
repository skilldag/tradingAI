# 深度解读 Markdown 全屏预览

**目标**：深度解读 Tab 三个 Markdown textarea 支持悬浮按钮进入全屏；默认只读预览，可切换编辑；关闭后同步触发既有 autosave。

**依赖**：[2026-06-06-strategy-insight-tab-design.md](./2026-06-06-strategy-insight-tab-design.md)

---

## 1. 非目标

- 分屏实时预览（仅 preview / edit toggle）
- 后端 Markdown 渲染 API
- insight Tab 以外 textarea（模块可复用，本版不绑定）

---

## 2. 作用字段

| 字段 | ID | 保存路径 |
|------|-----|----------|
| 策略总述 | `#insightBrief` | PUT `/insight/brief` |
| 本版实验归因 | `#insightRunNote` | PATCH `/research/runs/{id}` |
| 本版说明 | `#insightVersionBrief` | 发布时写入；编辑期仅本地 + publish |

历史版本只读时：可预览，全屏内编辑禁用。

---

## 3. UI

### 入口

每个 `.insight-field textarea` 外包 `position: relative` 容器，右上角悬浮 ⛶ 按钮，`title="全屏预览"`。

### 全屏 Overlay

```text
┌──────────────────────────────────────────────────────┐
│ {字段标题}        [预览 | 编辑]            [✕ 关闭] │
├──────────────────────────────────────────────────────┤
│ 预览：.md-preview 渲染区（overflow-y: auto）          │
│ 编辑：全屏 textarea（等宽，flex: 1）                  │
└──────────────────────────────────────────────────────┘
```

- `position: fixed; inset: 0; z-index: 310`（高于 Agent panel 300、源码最大化 200）
- 内容区 `max-width: 800px; margin: 0 auto; padding: 1.5rem`
- `body.md-fullscreen-open { overflow: hidden }`
- 关闭：✕ 按钮、Esc；**不**点遮罩关闭（防误关丢编辑）

### 模式

| 模式 | 默认 | 行为 |
|------|------|------|
| 预览 | ✓ | `marked` → `DOMPurify.sanitize` → `.md-preview` |
| 编辑 | | 全屏 textarea；切预览前同步字符串 |

关闭 overlay：写回原 textarea → `dispatchEvent(new Event('input', { bubbles: true }))` → 沿用 700ms debounce autosave。

---

## 4. 共享模块

**新增** `markdown-fullscreen.js` + `markdown-fullscreen.css`：

```javascript
CrqMarkdownFullscreen.bind(textareaEl, { title: "策略总述", readOnly: false });
```

- 单例 overlay，多次 `bind` 注册多个 textarea
- `readOnly` 由 `strategy-insight.js` 在 `hooks.isReadOnly()` 变化时更新
- Esc 在模块内注册；打开时 focus 预览区或编辑区

---

## 5. Markdown 依赖

vendored 静态资源（禁止 CDN）：

| 文件 | 用途 |
|------|------|
| `marked.min.js` | GFM 解析 |
| `dompurify.min.js` | XSS 消毒 |

`.md-preview` 深色样式：标题层级、`pre/code` 背景、`table` 边框、`a` 链接色，对齐 `strategy.html` CSS 变量。

---

## 6. 易错点

| 点 | 说明 |
|----|------|
| autosave 触发 | 必须 dispatch `input`，不能只改 `.value` |
| 只读策略 | 编辑 tab 禁用 + 全屏 edit toggle 隐藏或 disabled |
| z-index | 310，避免被 Agent / 源码最大化盖住 |
| 空内容 | 预览区显示「（空）」灰色占位，不报错 |
| run 切换 | 归因换 run 时若 overlay 打开则强制关闭（避免 note 与 run 错位） |
| DOMPurify | 渲染前必须 sanitize，禁止 `innerHTML = marked(...)` 直写 |

---

## 7. 改动文件

| 操作 | 路径 |
|------|------|
| 新增 | `crquant/resources/ui/assets/markdown-fullscreen.js` |
| 新增 | `crquant/resources/ui/assets/markdown-fullscreen.css` |
| 新增 | `crquant/resources/ui/assets/marked.min.js` |
| 新增 | `crquant/resources/ui/assets/dompurify.min.js` |
| 改 | `crquant/resources/ui/strategy.html` |
| 改 | `crquant/resources/ui/assets/strategy-insight.js` |

---

## 8. 验证

纯前端，无集成测试。手动：

1. 三字段均可 ⛶ 进入全屏，Markdown 渲染正确（标题、列表、代码块、表格）
2. 编辑 → 关闭 → 原 textarea 更新且 status 显示已保存
3. 历史版本只读：预览 OK，无编辑入口
4. Esc 关闭；overlay 打开时页面不可滚动
