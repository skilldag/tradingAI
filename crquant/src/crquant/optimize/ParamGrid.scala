package crquant.optimize

/** SMA 参数网格：仅保留 fast < slow 的有效组合 */
final case class ParamGrid(
    fastPeriods: Seq[Int],
    slowPeriods: Seq[Int]
):
  def combinations: Seq[(Int, Int)] =
    for
      f <- fastPeriods
      s <- slowPeriods
      if f < s
    yield (f, s)

  def size: Int = combinations.size
