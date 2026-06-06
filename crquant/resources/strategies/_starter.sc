import crquant.sdk._

// crquant 策略脚本（.sc）
// ① initialize：pool / topK / lookback / rebalance / commission
// ② handleBar：每个交易日 bar；调仓日再交易
// 命名空间：D=数据  M=选股/下单  T=日志/绘图
// 完整范例：内置 momentum_top10；API：源码 Tab「API 参考」

object Strategy extends StrategyLifecycle:

  override def initialize(ctx: StrategyContext): Unit =
    ctx.params.pool = "watchlist"
    ctx.params.topK = 5
    ctx.params.lookback = 20
    ctx.params.rebalance = "monthly_first"
    ctx.config.commission = Commission.aShareDefault

  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
    if !D.isRebalanceDay(ctx) then return
    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
