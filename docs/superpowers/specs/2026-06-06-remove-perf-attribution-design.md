# 移除绩效相关 UI 中的归因展示

**目标**：策略详情页绩效 Tab 与顶栏版本实验面板不再展示 run 归因；归因仅在深度解读 Tab 编辑与查看。

**依赖**：[2026-06-06-strategy-insight-tab-design.md](./2026-06-06-strategy-insight-tab-design.md)、[2026-06-06-strategy-version-chips-design.md](./2026-06-06-strategy-version-chips-design.md)

---

## 1. 非目标

- 移除深度解读 Tab「本版实验归因」textarea
- 修改发布校验（归因仍必填）
- 后端 API 或 `ResearchRun.note` 数据模型变更
- 从 `/versions` API 响应中删除 `noteExcerpt` 字段

---

## 2. 移除范围

| 位置 | 现状 | 改后 |
|------|------|------|
| 绩效 Tab `#perfRunNote` | 选中 run 后在 KPI 下显示完整 `run.note` | 删除元素与渲染逻辑 |
| 顶栏 `#versionRunsPanel` 每行 run | 显示 `noteExcerpt` 或「无归因」 | 仅显示日期 + 夏普 |

---

## 3. 保留

- 深度解读 Tab：归因 textarea、防抖保存、Markdown 预览
- 发布为新版本：归因非空校验
- 复制分析上下文：仍包含 run note
- 后端 `noteExcerpt` 字段（深度解读时间线、API 消费方仍可用）

---

## 4. UI 结构（改后）

**绩效 Tab：**
```text
Run [下拉]
[KPI 统计]
[净值曲线]
[成交明细]
```

**版本实验面板 run 行：**
```text
2026-06-01 · 夏普 0.85
```

---

## 5. 改动文件

| 操作 | 路径 | 说明 |
|------|------|------|
| 改 | `crquant/resources/ui/strategy.html` | 删除 `#perfRunNote`、`.version-run-note` CSS；`loadPerformance` 不再传 `note` |
| 改 | `crquant/resources/ui/assets/strategy-detail.js` | `loadRunPerformance` 移除 note 分支 |
| 改 | `crquant/resources/ui/assets/strategy-version.js` | `renderRunRows` 去掉归因 span |

---

## 6. 易错点

| 点 | 说明 |
|----|------|
| `loadPerformance` 调用点 | `strategy.html` 内多处传 `els.note`，需一并删除 |
| 纸面 Live note | 原 `perfRunNote` 对 `live_paper` 加前缀；移除后 Live 归因也只在深度解读查看 |
| 实验面板布局 | 去掉第二行后 `.version-run-row` 保持单行 flex 即可 |

---

## 7. 验证

手动检查：

1. 选有归因的 run → 绩效 Tab 无归因文字
2. 切换版本 chip → 实验面板仅日期/夏普
3. 深度解读 Tab 仍可编辑保存归因；发布仍要求归因非空
