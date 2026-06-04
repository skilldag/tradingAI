package crquant.selection

import java.time.Instant

object CrossSectionRank:

  def rank(
      scores: Map[String, Double],
      topK: Int,
      asOf: Instant,
      skipped: Seq[String],
      factorName: String = "momentum"
  ): RankResult =
    val valid  = scores.filter { case (_, v) => !v.isNaN }.toSeq.sortBy(-_._2)
    val ranked = valid.zipWithIndex.map { case ((sym, sc), i) => (sym, sc, i + 1) }.toVector
    val top    = ranked.take(topK.max(0)).map(_._1)
    RankResult(asOf, ranked, top, skipped.toVector, factorName)
