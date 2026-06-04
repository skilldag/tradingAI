# Proposal: AKTools → CSV 缓存

## 为什么
用户选择方案 B：AKTools 负责更新数据，crquant 回测路径保持 CSV 稳定，与 Phase 1 一致。

## 范围
- `AktoolsFetcher` + Parser + 示例 `FetchDailyCsv`
- 文档与 README 运维说明

## 非范围
- 回测在线拉数
- ETF/港股全部接口（先 `stock_zh_a_hist`）
