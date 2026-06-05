package crquant.workshop

import crquant.data.AShareCostConfig
import crquant.research.{AgentLink, ResearchRun, RunParams, ResearchStore}
import crquant.selection.{PoolSource, PortfolioBacktest, PortfolioUniverse}
import java.nio.file.Path

final case class RunOverrides(
    pool: Option[String] = None,
    topK: Option[Int] = None,
    lookbackDays: Option[Int] = None,
)

object StrategyRunner:

  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, ResearchRun] =
    try
      val sel = entry.spec.selection.getOrElse(return Left("策略无选股块"))
      val pool = overrides.pool.getOrElse(entry.defaultPool)
      val topK = overrides.topK.getOrElse(sel.topK)
      val lb   = overrides.lookbackDays.getOrElse(sel.params.getOrElse("lookbackDays", 20))
      val wlPath   = root.resolve("data/universe/watchlist.txt")
      val dataRoot = root.resolve("data")
      val source   = PoolSource.fromString(pool, wlPath)
      val loaded   = PortfolioUniverse.load(source, dataRoot)
      if loaded.feeds.size < 2 then return Left(s"need >= 2 symbols with qlib data, got ${loaded.feeds.size}")
      val cost = AShareCostConfig.loadFromMeta(dataRoot)
      val res  = PortfolioBacktest.run(
        loaded.feeds,
        topK = topK,
        lookback = lb,
        cost = cost,
        universeOn = loaded.universeOn,
      )
      val params = RunParams(
        pool = loaded.label,
        topK = topK,
        lookbackDays = lb,
        factorId = sel.factorId,
      )
      val run = ResearchStore.appendBacktest(
        dataRoot,
        params,
        res,
        res.equityTimes,
        trades = res.trades,
        strategyId = Some(strategyId),
        isDefault = isDefault,
        agentLink = agentLink,
        projectTitle = entry.title,
      )
      if isDefault then StrategyCatalog.linkDefaultRun(dataRoot, strategyId, run)
      Right(run)
    catch case e: Exception => Left(e.getMessage)
