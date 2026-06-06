package crquant.research

import crquant.backtest.PerformanceStats
import java.time.Instant

final case class RunParams(
    pool: String,
    topK: Int,
    lookbackDays: Int,
    factorId: String,
    asOf: String = ""
)

final case class RunStats(
    totalReturn: Double,
    annualizedReturn: Double,
    sharpeRatio: Double,
    maxDrawdown: Double,
    tradeCount: Int
)

object RunStats:
  def from(stats: PerformanceStats): RunStats =
    RunStats(
      totalReturn = stats.totalReturn,
      annualizedReturn = stats.annualizedReturn,
      sharpeRatio = stats.sharpeRatio,
      maxDrawdown = stats.maxDrawdown,
      tradeCount = stats.tradeCount,
    )

final case class RunArtifacts(
    equityCurve: Option[String] = None,
    selectionCsv: Option[String] = None,
    trades: Option[String] = None
)

final case class AgentLink(
    sessionId: String,
    label: String,
    summaryExcerpt: String = ""
)

final case class ResearchRun(
    id: String,
    createdAt: Instant,
    kind: String,
    projectId: String,
    projectTitle: String,
    params: RunParams,
    specSnapshot: Option[String],
    stats: Option[RunStats],
    artifacts: RunArtifacts,
    agentLink: Option[AgentLink],
    note: String,
    strategyId: Option[String] = None,
    isDefault: Boolean = false,
    schemaVersion: Int = 1,
    scriptHash: Option[String] = None,
)

final case class EquityCurveArtifact(
    runId: String,
    dates: Vector[String],
    values: Vector[Double],
    schemaVersion: Int = 1
)
