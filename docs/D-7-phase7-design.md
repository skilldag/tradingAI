# Phase 7：发布与工程化

## 命令
```bash
mill crquant.test
mill crquant.jar && ./scripts/install-local.sh
mill crquant.runMain examples.BenchmarkDemo
```

## 产出
- `RegressionSpec` 全链路冒烟
- `scripts/install-local.sh` → `io.crquant:crquant:0.1.0` 本地 Ivy
- `docs/D-crquant-current.md` 一页纸架构
- `openspec/specs/crquant.md` 系统真值

## 易错点
- `publishLocal` 仅本地 Ivy，非 Maven Central
- 示例在 `src/examples`，库用户引用 `crquant.*` 包即可

## OpenSpec
`openspec/changes/feat-phase7-release/`
