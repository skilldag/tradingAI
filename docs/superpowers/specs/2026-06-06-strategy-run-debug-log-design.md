# 策略回测调试日志（内存 · 源码 Tab 下）

**目标**：回测时收集 `ctx.log` / `T.log` + 运行摘要，在策略页**源码 Tab 编辑器下方**展示；**不写磁盘、不保留**。

---

## 决策

| 维度 | 选择 |
|------|------|
| 存储 | 无；仅 `PortfolioStrategyContext` 内存缓冲 |
| 生命周期 | 仅当次 POST `/run` 响应；页面刷新为空 |
| UI | 源码 Tab 内 `<pre>`，不另开 Tab |
| 内容 | B：脚本 logs + summary（pool/ret/sharpe/runId） |
| 成功后 | 留在源码 Tab，不自动跳绩效 |

---

## API

`POST /api/strategies/{id}/run` 成功：

```json
{
  "ok": true,
  "runId": "...",
  "summary": "pool=watchlist symbols=15\n...",
  "logs": ["line1", "line2"],
  "stats": { ... }
}
```

失败：`{ ok: false, error: "...", logs: [] }`（若有已收集 log 一并返回）

---

## 后端

- 删除 `SdkLog` 写 `data/strategies/sdk.log`
- `ctx.log` 只追加 `runLogLines`
- `StrategyRunOutcome(run, summary, logLines)`

---

## 前端

源码 Tab：`textarea#sourceEditor` 下方 `#runDebugLog`；运行前清空；返回后拼接 summary + logs。

---

## 非目标

- SSE 流式
- 历史 run 日志
- sdk.log 文件
