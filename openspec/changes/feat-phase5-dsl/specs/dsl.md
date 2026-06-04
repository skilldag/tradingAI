# Spec: dsl

## def_strategy.smaCross
- 编译期：`fast < slow`，`fast,slow >= 1`
- 运行期：与 `SmaCross(fast,slow,size)` 相同撮合结果

## StrategyDsl.build
- `intParam` 收集 fast/slow/size
- `on(Event.Bar)(ctx, i, bar => ...)`
- `on(Event.Tick|Order|Trade)` 注册但不影响回测（阶段 6）

## 一致性验收
同一 `TimeSeries` 上 `equityCurve` 逐元素相等（容差 1e-9）
