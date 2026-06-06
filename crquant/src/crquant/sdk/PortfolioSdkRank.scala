package crquant.sdk

import crquant.data.{Bar, TimeSeries}
import crquant.data.provider.FieldStore
import crquant.selection.{CrossSectionRank, Factor, MomentumFactor}
import crquant.sdk.RankResult as SdkRankResult
import java.time.Instant

/** 横截面 rank — Backtest / Live 共用 */
object PortfolioSdkRank:

  def rankOnDay(
      factorId: FactorId,
      lookback: Int,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      ctx: PortfolioStrategyContext,
      topK: Int,
  ): SdkRankResult =
    val day       = ctx.currentInstant.getOrElse(Instant.EPOCH)
    val closeBars = feeds.flatMap { case (sym, ts) => barOn(ts, day).map(sym -> _) }
    val allowed   = universeOn.map(_(day)).getOrElse(feeds.keySet)
    val factor: Factor = factorId match
      case FactorId.Momentum => MomentumFactor(lookback)
      case FactorId.Return   => MomentumFactor(lookback)
    val scores = closeBars
      .filter { case (sym, _) => allowed.contains(sym) }
      .flatMap { case (sym, bar) =>
        feeds.get(sym).flatMap(ts => factor.score(ts, bar.time).map(sym -> _))
      }
    val skipped = allowed.toSeq.filterNot(closeBars.contains)
    val ranked  = CrossSectionRank.rank(scores, topK, day, skipped, factor.name)
    SdkRankResult(ranked.top)

  def rankExprOnDay(
      exprId: String,
      lookback: Int,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      ctx: PortfolioStrategyContext,
      topK: Int,
      fieldStore: Option[FieldStore],
  ): SdkRankResult =
    val day     = ctx.currentInstant.getOrElse(Instant.EPOCH)
    val allowed = universeOn.map(_(day)).getOrElse(feeds.keySet).toSeq
    fieldStore match
      case Some(store) =>
        ExprEvalSelection.rankExpr(exprId, lookback, store, allowed, day, topK)
      case None =>
        SdkExprCatalog.parse(exprId) match
          case Left(_) => SdkRankResult(Vector.empty)
          case Right(_) =>
            rankOnDay(FactorId.Momentum, lookback, feeds, universeOn, ctx, topK)

  private def barOn(ts: TimeSeries, day: Instant): Option[Bar] =
    ts.bars.find(_.time == day)
