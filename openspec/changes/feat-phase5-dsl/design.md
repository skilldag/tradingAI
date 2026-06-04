# Design: Phase 5 DSL

## API
```scala
import crquant.dsl.def_strategy

val s = def_strategy.smaCross("SmaCross", fast = 5, slow = 20, size = 100)

StrategyDsl.build { b =>
  b.intParam("fast", 5)
  b.intParam("slow", 20)
  b.on(Event.Bar) { (ctx, i, bar) => ... }
}
```

## 宏
`StrategyMacros.smaCrossImpl` 展开为匿名 `Strategy`，逻辑等同 `SmaCross`。

## 易错
- 扩展 `on(Event.*)` 与宏生成类须在同一编译单元（避免重复默认参数）
- 自定义 `onBar` 块需自行处理指标 NaN
