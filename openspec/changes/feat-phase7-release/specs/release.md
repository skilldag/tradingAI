# Spec: release

## RegressionSpec
一条测试覆盖：SampleData → SMA → Cerebro → ParallelBacktest → LiveEngine，无异常且权益曲线非空。

## install-local
`./scripts/install-local.sh` 成功将 jar 安装到 `~/.ivy2/local/io.crquant/crquant/0.1.0/`。

## 版本
`crquant.CrquantVersion.version == "0.1.0"` 与 build.mill 一致。
