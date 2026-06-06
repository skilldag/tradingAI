package crquant.sdk

/** 包内访问 StrategyContext 运行时能力 */
private[sdk] object SdkRuntime:
  def apply(ctx: StrategyContext): StrategyRuntime =
    ctx match
      case rt: StrategyRuntime => rt
      case _ =>
        throw new IllegalStateException(
          "StrategyContext 未绑定 StrategyRuntime（仅引擎内 PortfolioStrategyContext 合法）",
        )
