package crquant.workshop

import crquant.research.{AgentLink, ResearchRun}
import crquant.script.StrategySourceStore
import java.nio.file.Path

final case class RunOverrides(
    pool: Option[String] = None,
    topK: Option[Int] = None,
    lookbackDays: Option[Int] = None,
    mode: Option[String] = None,
)

final case class StrategyRunOutcome(
    run: ResearchRun,
    summary: String,
    logLines: Vector[String],
)

object StrategyRunner:

  def runBacktest(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, StrategyRunOutcome] =
    run(root, entry, overrides, strategyId, isDefault, agentLink)

  def run(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, StrategyRunOutcome] =
    StrategySourceStore.read(root, strategyId).flatMap { source =>
      val live = overrides.mode.exists(m => m == "live" || m == "live_paper")
      if live then
        crquant.sdk.StrategySdkRunner.runLivePaper(
          root, entry, source, overrides, strategyId, isDefault, agentLink,
        )
      else
        crquant.sdk.StrategySdkRunner.runBacktest(
          root, entry, source, overrides, strategyId, isDefault, agentLink,
        )
    }
