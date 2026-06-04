# Phase 3：事件驱动回测

## 事件顺序
1. `fillAtOpen` — 执行上一 bar 挂单 @ 当前 open  
2. `strategy.onBar` — 产生新挂单  
3. `equityAtClose` — 记录权益  

## 命令
```bash
mill crquant.runMain examples.BacktestDemo
mill crquant.test
```

## 易错点
- 首根 K 线只跑策略、不撮合（无上一根挂单）
- `sell(size)` 实际卖出 `min(size, position)`
- 指标在 `init` 预计算，避免 onBar 重复算

## OpenSpec
`openspec/changes/feat-phase3-backtest/`
