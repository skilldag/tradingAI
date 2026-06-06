package crquant.workshop

import crquant.research.{AgentLink, ResearchRun}
import crquant.script.{SourceKind, StrategyScriptRunner, StrategySourceStore}
import java.nio.file.Path

final case class RunOverrides(
    pool: Option[String] = None,
    topK: Option[Int] = None,
    lookbackDays: Option[Int] = None,
    mode: Option[String] = None,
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
    run(root, entry, overrides, strategyId, isDefault, agentLink)

  def run(
      root: Path,
      entry: StrategyCatalogEntry,
      overrides: RunOverrides,
      strategyId: String,
      isDefault: Boolean = false,
      agentLink: Option[AgentLink] = None,
  ): Either[String, ResearchRun] =
    StrategySourceStore.read(root, strategyId).flatMap { case (source, kind) =>
      val live = overrides.mode.exists(m => m == "live" || m == "live_paper")
      kind match
        case SourceKind.Scala =>
          if live then
            crquant.sdk.StrategySdkRunner.runLivePaper(
              root, entry, source, overrides, strategyId, isDefault, agentLink,
            )
          else
            crquant.sdk.StrategySdkRunner.runBacktest(
              root, entry, source, overrides, strategyId, isDefault, agentLink,
            )
        case SourceKind.Crq =>
          if live then Left("live 模式仅支持 .sc SDK 策略")
          else
            StrategyScriptRunner.runBacktest(
              root, entry, source, overrides, strategyId, isDefault, agentLink,
            )
    }
