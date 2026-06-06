package crquant.sdk

import crquant.data.AShareCostConfig
import crquant.data.DataHub
import crquant.live.RiskMonitor
import crquant.research.{AgentLink, ResearchRun, RunParams, ResearchStore}
import crquant.script.StrategySourceStore
import crquant.selection.*
import crquant.workshop.{RunOverrides, StrategyCatalogEntry, StrategyRunOutcome}
import java.nio.file.Path
import java.time.ZoneOffset

/** 解析 .sc 并驱动组合回测 / 纸面 Live */
object StrategySdkRunner:

  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      source: String,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, StrategyRunOutcome] =
    runWithMode(root, entry, source, overrides, strategyId, isDefault, agentLink, live = false)

  def runLivePaper(
      root: Path,
      entry: StrategyCatalogEntry,
      source: String,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, StrategyRunOutcome] =
    runWithMode(root, entry, source, overrides, strategyId, isDefault, agentLink, live = true)

  private def runWithMode(
      root: Path,
      entry: StrategyCatalogEntry,
      source: String,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean,
      agentLink: Option[AgentLink],
      live: Boolean,
  ): Either[String, StrategyRunOutcome] =
    ScalaScriptSession.load(source) match
      case Left(err) => Left(err)
      case Right(lifecycle) =>
        try
          val runMode = if live then RunMode.Live else RunMode.Backtest
          val ctx     = PortfolioStrategyContext(runMode = runMode)
          val loaded  = prepareContext(root, ctx, overrides, strategyId) match
            case Left(e)  => return Left(e)
            case Right(l) => l

          val dataRoot    = root.resolve("data")
          val cost        = ctx.config.effectiveCost
          val hubOpt      = DataHub.tryLoad(dataRoot)
          hubOpt.foreach(DDataHub.bind)
          val minuteFeeds = MinuteBarStore.loadOptional(dataRoot, loaded.feeds.keySet)
          ctx.config.tickImmediate = live || minuteFeeds.nonEmpty

          val params = RunParams(
            pool = loaded.label,
            topK = ctx.params.topK,
            lookbackDays = ctx.params.lookback,
            factorId = "momentum",
          )
          val scriptHash = StrategySourceStore.hash(source)

          val (run, stats, rebalanceCount) =
            if live then
              val risk = RiskMonitor(ctx.config.initialCash)
              val result = PortfolioLiveLoop.run(
                lifecycle,
                ctx,
                loaded.feeds,
                loaded.universeOn,
                ctx.params.topK,
                cost,
                minuteFeeds = minuteFeeds,
                fieldStore = hubOpt.map(_.store),
                risk = risk,
              )
              val run = ResearchStore.appendLivePaper(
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
              (run, result.stats, result.tickCount)
            else
              val result = PortfolioBacktestLoop.run(
                lifecycle,
                ctx,
                loaded.feeds,
                loaded.universeOn,
                ctx.params.topK,
                cost,
                fieldStore = hubOpt.map(_.store),
                minuteFeeds = minuteFeeds,
              )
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
              (run, result.stats, result.rebalanceLog.size)

          if isDefault then crquant.workshop.StrategyCatalog.linkDefaultRun(dataRoot, strategyId, run)
          UserStoreFile.save(dataRoot, strategyId, ctx.userStore.toMap)
          val logLines = ctx.takeRunLog()
          val summary  = formatSummary(loaded.label, loaded.feeds.size, rebalanceCount, stats, run, live)
          Right(StrategyRunOutcome(run, summary, logLines))
        catch case e: Exception => Left(e.getMessage)

  private def formatSummary(
      pool: String,
      symbolCount: Int,
      rebalanceCount: Int,
      stats: crquant.backtest.PerformanceStats,
      run: ResearchRun,
      live: Boolean,
  ): String =
    val tr = stats.totalReturn * 100
    val sh = stats.sharpeRatio
    val dd = stats.maxDrawdown * 100
    val kind = if live then "live_paper" else "backtest"
    val rebLabel = if live then "ticks" else "rebalances"
    s"""pool=$pool symbols=$symbolCount
       |$rebLabel=$rebalanceCount trades=${stats.tradeCount}
       |total ret: ${tr.formatted("%.2f")}%
       |sharpe: ${sh.formatted("%.4f")}
       |max dd: ${dd.formatted("%.2f")}%
       |research run: ${run.id} ($kind)""".stripMargin

  private def prepareContext(
      root: Path,
      ctx: PortfolioStrategyContext,
      overrides: RunOverrides,
      strategyId: String,
  ): Either[String, PortfolioUniverse.Loaded] =
    val dataRoot = root.resolve("data")
    UserStoreFile.load(dataRoot, strategyId).foreach { case (k, v) => ctx.userStore.update(k, v) }

    if overrides.pool.isDefined then ctx.params.pool = overrides.pool.get
    if overrides.topK.isDefined then ctx.params.topK = overrides.topK.get
    if overrides.lookbackDays.isDefined then ctx.params.lookback = overrides.lookbackDays.get

    val wlPath     = root.resolve("data/universe/watchlist.txt")
    val sourcePool = PoolSource.fromString(ctx.params.pool, wlPath)
    val loaded     = PortfolioUniverse.load(sourcePool, dataRoot)
    if loaded.feeds.size < 2 then Left(s"need >= 2 symbols with qlib data, got ${loaded.feeds.size}")
    else
      val days = PortfolioBacktestLoop.tradingDays(loaded.feeds)
      if days.nonEmpty then
        val startLd = days.head.atZone(ZoneOffset.UTC).toLocalDate
        val endLd   = days.last.atZone(ZoneOffset.UTC).toLocalDate
        ctx.setDateRange(startLd, endLd)
      ctx.setInstruments(loaded.feeds.keys.toSeq.sorted)
      ctx.config.commission = AShareCostConfig.loadFromMeta(dataRoot)
      ctx.setDataRoot(dataRoot, strategyId)
      Right(loaded)
