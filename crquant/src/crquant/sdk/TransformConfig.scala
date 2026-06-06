package crquant.sdk

/** M.transform 配置 — 对齐 BigQuant transform.v2 子集 */
final case class TransformConfig(
    dropNull: Boolean = false,
    clipLower: Option[Double] = None,
    clipUpper: Option[Double] = None,
    columnRules: Seq[ColumnTransformRule] = Seq.empty,
    exceptColumns: Set[String] = Set("date", "instrument"),
)

sealed trait ColumnTransformRule

object ColumnTransformRule:
  final case class Regex(pattern: String, op: TransformOp) extends ColumnTransformRule
  final case class Column(name: String, op: TransformOp)     extends ColumnTransformRule

enum TransformOp:
  case Scale(factor: Double)
  case Log
  case Identity
