# Strategy source (`.sc` only)

## Storage

- Builtin: `resources/strategies/{id}.sc`
- User copy: `data/strategies/{id}.sc`

## Execution

- `StrategyRunner` → `StrategySdkRunner` (backtest / live_paper)
- Validation: `ScalaScriptSession.validate` + `isScalaSource`

## Removed

- CrQ DSL entirely: `.crq`, `CrqParser`, `StrategyScriptRunner`, no runtime cleanup of legacy files
