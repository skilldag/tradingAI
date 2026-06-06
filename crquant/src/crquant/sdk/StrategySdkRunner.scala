package crquant.sdk

import crquant.data.AShareCostConfig
import crquant.data.DataHub
import crquant.live.RiskMonitor
import crquant.research.{AgentLink, ResearchRun, RunParams, ResearchStore}
import crquant.script.StrategySourceStore
import crquant.selection.*
import crquant.workshop.{RunOverrides, StrategyCatalogEntry}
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
  ): Either[String, ResearchRun] =
    runWithMode(root, entry, source, overrides, strategyId, isDefault, agentLink, live = false)

  def runLivePaper(
      root: Path,
      entry: StrategyCatalogEntry,
      source: String,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, ResearchRun] =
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
  ): Either[String, ResearchRun] =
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

          val run =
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
              ResearchStore.appendLivePaper(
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
              ResearchStore.appendBacktest(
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
          UserStoreFile.save(dataRoot, strategyId, ctx.userStore.toMap)
          Right(run)
        catch case e: Exception => Left(e.getMessage)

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
