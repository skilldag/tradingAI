# Phase 5：策略宏 DSL

## API
```scala
import crquant.dsl.def_strategy
import crquant.dsl.{Event, StrategyDsl}

// 宏：编译期校验 fast/slow/size，展开为 SmaCross(...)
val s = def_strategy.smaCross("SmaCross", fast = 5, slow = 20, size = 100)

StrategyDsl.build { b =>
  b.intParam("fast", 5)
  b.intParam("slow", 20)
  b.on(Event.Bar) { (ctx, i, bar) => ... }  // 自定义逻辑
}
```

## 命令
```bash
mill crquant.runMain examples.DslDemo
mill crquant.test
```

## 易错点
- `fast >= slow` 在编译期报错
- 自定义 `on(Event.Bar)` 后勿再 `smaCrossTemplate()`
- `on(Event.Tick)` 仅占位，回测循环仍只调 `onBar`

## OpenSpec
`openspec/changes/feat-phase5-dsl/`
