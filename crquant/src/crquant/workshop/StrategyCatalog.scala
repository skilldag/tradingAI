package crquant.workshop

import crquant.script.UserStrategyStore
import crquant.research.ResearchRun
import io.circe.*
import io.circe.parser.*
import io.circe.syntax.*
import java.nio.file.{Files, Path}

final case class StrategyCatalogEntry(
    id: String,
    title: String,
    tags: List[String],
    risk: String,
    summary: String,
    interpretation: String,
    spec: StrategySpec,
    defaultPool: String,
    defaultRunId: Option[String] = None,
)

final case class SummaryKpi(
    totalReturn: Double,
    sharpeRatio: Double,
    maxDrawdown: Double,
)

object SummaryKpi:
  import io.circe.generic.semiauto.*
  given Encoder[SummaryKpi] = deriveEncoder
  given Decoder[SummaryKpi] = deriveDecoder

final case class StrategyIndexEntry(
    defaultRunId: Option[String],
    summaryKpi: Option[SummaryKpi],
)

object StrategyIndexEntry:
  import io.circe.generic.semiauto.*
  given Encoder[StrategyIndexEntry] = deriveEncoder
  given Decoder[StrategyIndexEntry] = deriveDecoder

object StrategyCatalog:

  private val momentumTop10 = StrategyTemplates.all.find(_.id == "momentum_top10").get
  private val momentumSma   = StrategyTemplates.all.find(_.id == "momentum_sma").get

  val entries: List[StrategyCatalogEntry] = List(
    StrategyCatalogEntry(
      id = momentumTop10.id,
      title = momentumTop10.title,
      tags = momentumTop10.tags,
      risk = momentumTop10.risk,
      summary = "20日价格动量横截面排名，每月首个交易日调仓，次日开盘等权持有 Top10。",
      interpretation =
        """## 逻辑
动量因子假设近期强势股延续趋势；横截面 TopK 等权组合。

## 适用
趋势较明显的阶段；震荡市可能频繁换手。

## 风险
单因子暴露；小池子样本有限。""",
      spec = momentumTop10.spec,
      defaultPool = "watchlist",
    ),
    StrategyCatalogEntry(
      id = momentumSma.id,
      title = momentumSma.title,
      tags = momentumSma.tags,
      risk = momentumSma.risk,
      summary = "动量选股 Top5，叠加双均线交叉单票择时（示例组合策略）。",
      interpretation =
        """## 逻辑
选股层用 20 日动量；择时层为 fast/slow 均线交叉（UC4 单票示例）。

## 说明
组合回测（UC3）仅执行选股+调仓；择时块供工坊与 UC4 预填。""",
      spec = momentumSma.spec,
      defaultPool = "watchlist",
    ),
  )

  val builtinIds: Set[String] = entries.map(_.id).toSet

  def get(id: String): Option[StrategyCatalogEntry] =
    entries.find(_.id == id)

  def resolve(dataRoot: Path, id: String): Option[StrategyCatalogEntry] =
    get(id).orElse(UserStrategyStore.get(dataRoot, id).map(UserStrategyStore.toCatalogEntry))

  def listAll(dataRoot: Path): List[StrategyCatalogEntry] =
    entries ++ UserStrategyStore.list(dataRoot).map(UserStrategyStore.toCatalogEntry)

  def isUserStrategy(dataRoot: Path, id: String): Boolean =
    UserStrategyStore.exists(dataRoot, id)

  def withDefaultRun(entry: StrategyCatalogEntry, runId: Option[String]): StrategyCatalogEntry =
    entry.copy(defaultRunId = runId)

  def indexPath(dataRoot: Path): Path =
    crquant.research.ResearchStore.researchRoot(dataRoot).resolve("strategies.json")

  def loadIndex(dataRoot: Path): Map[String, StrategyIndexEntry] =
    val path = indexPath(dataRoot)
    if !Files.exists(path) then Map.empty
    else
      decode[Map[String, StrategyIndexEntry]](Files.readString(path)) match
        case Right(m) => m
        case Left(_)  => Map.empty

  def saveIndex(dataRoot: Path, index: Map[String, StrategyIndexEntry]): Unit =
    Files.createDirectories(indexPath(dataRoot).getParent)
    Files.writeString(indexPath(dataRoot), index.asJson.spaces2)

  def linkDefaultRun(dataRoot: Path, strategyId: String, run: ResearchRun): Unit =
    val kpi = run.stats.map(s => SummaryKpi(s.totalReturn, s.sharpeRatio, s.maxDrawdown))
    val idx = loadIndex(dataRoot).updated(strategyId, StrategyIndexEntry(Some(run.id), kpi))
    saveIndex(dataRoot, idx)

  def summaryKpi(dataRoot: Path, strategyId: String): Option[SummaryKpi] =
    loadIndex(dataRoot).get(strategyId).flatMap(_.summaryKpi)

  def defaultRunId(dataRoot: Path, strategyId: String): Option[String] =
    loadIndex(dataRoot).get(strategyId).flatMap(_.defaultRunId)

  def sourceText(entry: StrategyCatalogEntry): String =
    val sel = entry.spec.selection
      .map(s => s"选股: ${s.factorId}(lookback=${s.params.getOrElse("lookbackDays", 20)}) → topK=${s.topK}")
      .getOrElse("选股: 未定义")
    val tim = entry.spec.timing
      .map(t => s"择时: ${t.strategyId} params=${t.params}")
      .getOrElse("择时: 无（UC3 组合回测不启用）")
    s"""$sel
       |$tim
       |调仓: 每月首个交易日，次日开盘等权
       |费用: AShareCostConfig.Default
       |默认池: ${entry.defaultPool}""".stripMargin
