package crquant.selection

import java.time.Instant

final case class RankResult(
    asOf: Instant,
    ranked: Vector[(symbol: String, score: Double, rank: Int)],
    top: Vector[String],
    skipped: Vector[String],
    factorName: String
)
