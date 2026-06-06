import crquant.sdk._

object Strategy extends StrategyLifecycle:

  override def initialize(ctx: StrategyContext): Unit =
    ctx.params.pool = "watchlist"
    ctx.params.topK = 10
    ctx.params.lookback = 20
    ctx.params.rebalance = "monthly_first"
    ctx.config.commission = Commission.aShareDefault

  override def handleBar(ctx: StrategyContext, data: BarData): Unit =
    if !D.isRebalanceDay(ctx) then return
    val ranked = M.rank(ctx, FactorId.Momentum, ctx.params.lookback)
    M.trade.rebalanceEqualWeight(ctx, ranked.top(ctx.params.topK))
