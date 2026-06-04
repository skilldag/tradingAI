# Design: Phase 7

## 发布坐标
- `io.crquant::crquant:0.1.0`
- `mill crquant.publishLocal` 安装到本地 ~/.ivy2

## 回归
单测 `RegressionSpec` 串联：数据 → 指标 → 回测 → 并行 → 模拟实盘

## 文档层次
| 文件 | 用途 |
|------|------|
| `README.md` | 快速上手 |
| `docs/README.md` | 阶段文档索引 |
| `docs/D-crquant-current.md` | 当前架构一页纸 |
| `openspec/specs/crquant.md` | OpenSpec 真值 |
