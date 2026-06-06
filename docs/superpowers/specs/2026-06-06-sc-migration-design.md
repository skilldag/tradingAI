# `.sc` 统一策略源（删除 CrQ `.crq`）

**目标**：策略执行与编辑 **仅 `.sc` + `crquant.sdk`**；删除 CrQ 全部运行时与仓库内 `.crq` 模板；旧逻辑用 Scala 重写。

**依赖**：`feat-ammonite-sdk`（R1–R8 已交付）

---

## 1. 非目标

- 不保留任何 CrQ 代码路径（含读时删 `.crq`）
- 不提供 `.crq` 编辑、校验、Agent 生成
- 不改控制台 Workshop 的 `StrategySpec` 路径（UC2/UC3）
- 不重命名 JS 全局 `CrqEquityChart` 等

---

## 2. 读取路径

```text
StrategySourceStore.read(root, id)
  1. data/strategies/{id}.sc    → 返回
  2. resources/strategies/{id}.sc（builtin）
```

- 无用户 `.sc` → builtin
- 未知 id → `Left`
- 磁盘上若仍有 `.crq`：**不读、不删、不处理**

---

## 3. Scala 重写（builtin 模板）

| 旧 `.crq` | 新 `.sc` |
|-----------|----------|
| `momentum_top10.crq` | `momentum_top10.sc` |
| `momentum_sma.crq` | `momentum_sma.sc` |

---

## 4. 删除清单

| 删除 | 替代 |
|------|------|
| `CrqAst` / `CrqParser` / `CrqValidator` | — |
| `CrqInterpreter` / `PortfolioContext` | `crquant.sdk.*` |
| `StrategyScriptRunner` | `StrategySdkRunner` |
| `ScriptApiRegistry` | `SdkRegistry` |
| `resources/strategies/*.crq` | `*.sc` |
| `StrategyScriptIntegration` | `StrategySdkIntegration` |

---

## 5. 易错

| 点 | 说明 |
|----|------|
| 复活 CrqParser | 禁止 |
| Workshop Spec vs 脚本 | Spec 管 UC2/UC3；策略页/run 只认 `.sc` |
| `write()` 校验 | `isScalaSource` + `ScalaScriptSession.validate` |

---

## 6. 测试

`ScOnlySourceIntegration`：无用户副本读 builtin；用户 `.sc` 优先。
