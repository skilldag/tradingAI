package crquant.script

import crquant.data.{AShareCostConfig, Bar, TimeSeries}
import crquant.research.{AgentLink, ResearchRun, RunParams, ResearchStore}
import crquant.selection.*
import crquant.workshop.{RunOverrides, StrategyCatalogEntry}
import java.nio.file.Path
import java.time.Instant

/** 解析 .crq 并驱动组合回测 */
object StrategyScriptRunner:

  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      source: String,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, ResearchRun] =
    val (_, validation) = CrqValidator.validateSource(source)
    if !validation.ok then
      val msg = validation.errors.map(e => s"L${e.line}: ${e.msg}").mkString("; ")
      return Left(msg)
    val mod = CrqParser.parse(source).module.get

    try
      val ctxPort = PortfolioContext()
      CrqInterpreter.runInitialize(mod, ctxPort) match
        case Left(e) => return Left(e)
        case _       => ()

      val poolOverride = overrides.pool
      if poolOverride.isDefined then ctxPort.pool = poolOverride.get
      if overrides.topK.isDefined then ctxPort.topK = overrides.topK.get
      if overrides.lookbackDays.isDefined then ctxPort.lookback = overrides.lookbackDays.get

      val wlPath   = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val sourcePool = PoolSource.fromString(ctxPort.pool, wlPath)
      val loaded     = PortfolioUniverse.load(sourcePool, dataRoot)
      if loaded.feeds.size < 2 then return Left(s"need >= 2 symbols with qlib data, got ${loaded.feeds.size}")

      val cost   = AShareCostConfig.loadFromMeta(dataRoot)
      val result = execute(mod, ctxPort, loaded.feeds, loaded.universeOn, ctxPort.topK, cost)
      val params = RunParams(
        pool = loaded.label,
        topK = ctxPort.topK,
        lookbackDays = ctxPort.lookback,
        factorId = "momentum",
      )
      val scriptHash = StrategySourceStore.hash(source)
      val run = ResearchStore.appendBacktest(
        dataRoot,
        params,
        result,
        result.equityTimes,
        trades = result.trades,
        strategyId = Some(strategyId),
        isDefault = isDefault,
        agentLink = agentLink,
        projectTitle = entry.title,
        scriptHash = Some(scriptHash),
      )
      if isDefault then crquant.workshop.StrategyCatalog.linkDefaultRun(dataRoot, strategyId, run)
      Right(run)
    catch case e: Exception => Left(e.getMessage)

  private def execute(
      mod: CrqModule,
      ctxPort: PortfolioContext,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      topK: Int,
      cost: AShareCostConfig,
  ): PortfolioBacktestResult =
    val days       = unionTradingDays(feeds)
    val rebDays    = RebalanceSchedule.monthlyFirstTradingDays(days).toSet
    val broker     = PortfolioBroker(100_000.0, cost)
    val factor     = MomentumFactor(ctxPort.lookback)
    val equity     = Vector.newBuilder[Double]
    val eqTimes    = Vector.newBuilder[Instant]
    val log        = Vector.newBuilder[(Instant, Vector[String])]
    var targetNext = Option.empty[Vector[String]]
    val barData    = new ScriptBarData

    ctxPort.bindRuntime(
      rebalanceDays = rebDays,
      rank = (factorId, lb) =>
        val f = if factorId == "momentum" then MomentumFactor(lb) else factor
        rankOnDay(f, feeds, universeOn, ctxPort.currentDayOpt, topK),
      universe = feeds.keySet,
    )

    days.foreach { day =>
      val openBars  = openBarsOn(feeds, day)
      val closeBars = closeBarsOn(feeds, day)

      targetNext match
        case Some(target) =>
          if openBars.nonEmpty then
            broker.executeRebalance(target, openBars, topK)
            log += day -> target
          targetNext = None
        case None => ()

      ctxPort.setDay(day)
      ctxPort.bindRuntime(
        rebalanceDays = rebDays,
        rank = (factorId, lb) =>
          val f = if factorId == "momentum" then MomentumFactor(lb) else factor
          rankOnDay(f, feeds, universeOn, Some(day), topK),
        universe = feeds.keySet,
      )

      CrqInterpreter.runBeforeTrading(mod, ctxPort) match
        case Left(e) => throw new IllegalStateException(e)
        case _       => ()

      CrqInterpreter.runHandleData(mod, ctxPort, barData) match
        case Left(e) => throw new IllegalStateException(e)
        case _       => ()

      ctxPort.consumeTarget().foreach { target =>
        targetNext = Some(target)
      }

      val closePrices = closeBars.map { case (s, b) => s -> b.close }
      if closePrices.nonEmpty then
        equity += broker.equityAtClose(closePrices)
        eqTimes += day
    }

    val curve = equity.result()
    PortfolioBacktestResult(
      equityCurve = curve,
      equityTimes = eqTimes.result(),
      rebalanceLog = log.result(),
      trades = broker.trades,
      stats = crquant.backtest.Analyzer.fromEquity(curve, broker.trades.map(t =>
        crquant.backtest.Trade(t.time, t.side, t.size, t.price, t.commission)
      )),
    )

  private def rankOnDay(
      factor: Factor,
      feeds: Map[String, TimeSeries],
      universeOn: Option[Instant => Set[String]],
      day: Option[Instant],
      topK: Int,
  ): ScriptRankResult =
    day match
      case None => ScriptRankResult(Vector.empty)
      case Some(d) =>
        val closeBars = feeds.flatMap { case (sym, ts) => barOn(ts, d).map(sym -> _) }
        val allowed   = universeOn.map(_(d)).getOrElse(feeds.keySet)
        val scores = closeBars
          .filter { case (sym, _) => allowed.contains(sym) }
          .flatMap { case (sym, bar) =>
            feeds.get(sym).flatMap(ts => factor.score(ts, bar.time).map(sym -> _))
          }
        val skipped = allowed.toSeq.filterNot(closeBars.contains)
        val ranked  = CrossSectionRank.rank(scores, topK, d, skipped, factor.name)
        ScriptRankResult(ranked.top)

  private def unionTradingDays(feeds: Map[String, TimeSeries]): Vector[Instant] =
    feeds.values.flatMap(_.bars.map(_.time)).toSet.toVector.sortBy(_.toEpochMilli)

  private def openBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    feeds.flatMap { case (sym, ts) => barOn(ts, day).map(sym -> _) }

  private def closeBarsOn(feeds: Map[String, TimeSeries], day: Instant): Map[String, Bar] =
    openBarsOn(feeds, day)

  private def barOn(ts: TimeSeries, day: Instant): Option[Bar] =
    ts.bars.find(_.time == day)
