# 策略工坊：UI + 引擎能力注册

**目标**：对话收敛策略假设 → 编译进 UC2/UC3 已有步骤；Agent 必须知晓当前代码真实能力。

**依赖**：[2026-06-06-quant-shell-agent-design.md](./2026-06-06-quant-shell-agent-design.md)

---

## 1. 核心原则

| 原则 | 说明 |
|------|------|
| 能力来自代码 | `EngineRegistry` 与 `Factor`/`Strategy` 实现同处维护，禁止 Agent 臆造因子 |
| Spec 是编译输入 | `StrategySpec` 不是通用策略语言，只描述注册表内 id + 参数 |
| 不支持则诚实 | 编译失败 → 卡片块标黄，不给「去验证」 |
| 扩能力改代码 | 新因子 = 新 `Factor` + 在 `EngineRegistry` 注册一行 |

---

## 2. UI（已定）

- **布局**：主区 UC1.5 草稿卡片 + Dock「工坊」Tab；流程条插入「策略工坊」
- **入口**：三条 starter chip → 同一多轮对话
- **卡片三块**：选股假设 / 择时规则 / 数据就绪（可编译性，非「聊完」）
- **锁定**：三块全绿 → 预填 UC2/UC3，用户手动跑验证

---

## 3. 后台模块

```text
crquant.workshop/
  EngineRegistry     ← 能力元数据 + 构建 Factor/Timing（单一事实来源）
  StrategySpec       ← 草稿 JSON 模型
  StrategyCompiler   ← Spec + pool 快照 → 块状态 + UC 参数
  StrategyTemplates  ← 内置推荐模板（引用 Registry id）
```

**Agent Tools**

| Tool | 作用 |
|------|------|
| `crquant_engine_capabilities` | 返回 Registry JSON（对话前/收敛时必查） |
| `crquant_validate_strategy_spec` | 校验 Spec，返回三块状态 + uc2/uc3 参数 |

**HTTP**

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/workshop/capabilities` | UI / 调试 |
| POST | `/api/workshop/validate` | body: StrategySpec JSON |

---

## 4. StrategySpec（一期 schema）

```json
{
  "name": "动量 Top10",
  "selection": { "factorId": "momentum", "params": { "lookbackDays": 20 }, "topK": 10 },
  "timing": { "strategyId": "sma_cross", "params": { "fast": 5, "slow": 20, "size": 100 } }
}
```

**一期注册表**

| factorId | 实现 |
|----------|------|
| `momentum` | `MomentumFactor` |

| strategyId | 实现 |
|------------|------|
| `sma_cross` | `SmaCross` |

---

## 5. Agent 收场规则

1. 探讨前先调 `crquant_engine_capabilities`
2. 用户提到未注册 id → 明说「引擎暂不支持，可选：换模板 / 后续加代码实现 xxx」
3. 收敛后调 `crquant_validate_strategy_spec`；`dataReady=false` 时引导 UC1
4. 禁止声称已回测验证

---

## 6. 易错点

| 点 | 说明 |
|----|------|
| Registry 与实现漂移 | 新增 `Factor` 必须同步 `EngineRegistry.register` |
| Agent 不查 capabilities | system prompt 硬规则 + tool description 强调 |
| Spec 当代码 | 超出 Registry 的一律 validation 失败，不生成 Scala |

---

## 7. 分期

| 期 | 交付 |
|----|------|
| **P1 后台** | Registry + Compiler + Tools + API + 集成测 |
| **P2 UI** | UC1.5 卡片、Dock 工坊 Tab、lock 预填 |
| **P3** | Session 多轮、模板推荐、URL 解析 |
