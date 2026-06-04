package crquant.workshop

/** 策略工坊草稿 — 仅含 Registry 内 id + 参数 */
final case class StrategySpec(
    name: String,
    selection: Option[SelectionSpec] = None,
    timing: Option[TimingSpec] = None,
    source: String = "workshop"
)

final case class SelectionSpec(
    factorId: String,
    params: Map[String, Int] = Map.empty,
    topK: Int = 5
)

final case class TimingSpec(
    strategyId: String,
    params: Map[String, Int] = Map.empty
)

final case class PoolSnapshot(symbols: List[PoolSymbol])

final case class PoolSymbol(symbol: String, hasQfq: Boolean)
