# feat-m-derived-join-t-plot

补 BigQuant 研究链三件套：`M.derived_feature_extractor`、`M.join`、`T.plot`。

设计：`docs/superpowers/specs/2026-06-06-m-derived-join-t-plot-design.md`

## Why

D/M bulk 已覆盖 generalFeatureExtractor + filter；与 BigQuant AI 策略 prepare 链仍缺 derived、join 和策略内 plot。

## What Changes

- `M.derivedFeatureExtractor(inputPanel, exprs)` — 四则 + `rank(expr)`
- `M.join(left, right)` — `(date, instrument)` inner join
- `T.plot` / `T.plotEquity` — 写 `data/strategies/plots/*.json`
