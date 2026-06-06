# Tasks: feat-ammonite-sdk

## A1: SDK 契约
- [x] `crquant.sdk` 类型与 trait（lifecycle、context、calendar、data、account、trade、selection）
- [x] `PortfolioStrategyContext` / `PortfolioBarData`
- [x] `SdkRegistry`

## A2: 回测循环 + 脚本加载
- [x] `PortfolioBacktestLoop`（从 StrategyScriptRunner 抽出）
- [x] `ScalaScriptSession` 编译加载 `.sc`（dotty Main + ClassLoader）
- [x] `StrategySdkRunner`

## A3: 存储 + HTTP + Runner
- [x] `StrategySourceStore` 优先 `.sc`
- [x] `StrategyRunner` / `StrategyBackend` 路由 .sc vs .crq
- [x] `resources/strategies/momentum_top10.sc`

## A4: Agent + 测试
- [x] `ScriptTools` 支持 SdkRegistry + `.sc` validate
- [x] 集成测 `StrategySdkIntegration`
- [x] `mill crquant.test` 全绿（338）

## 后续（非本 change）
- [x] `strategy.html` scriptHash 提示（feat-strategy-script S3）
- [x] R2: orderTargetPercent、handleOrder 回调（feat-ammonite-sdk-r2）
