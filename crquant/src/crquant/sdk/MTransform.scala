package crquant.sdk

import scala.util.matching.Regex

object MTransform:

  def transform(data: FeaturePanel, config: TransformConfig): Either[String, FeaturePanel] =
    val compiled = compileRules(config.columnRules)
    var rows = data.rows.map { row =>
      val feats = row.features.map { case (k, v) =>
        k -> clip(applyRules(compiled, k, v), config.clipLower, config.clipUpper)
      }
      row.copy(features = feats)
    }
    if config.dropNull then
      rows = rows.filter { r => r.features.values.forall(v => !v.isNaN) }
    Right(FeaturePanel(rows, data.groupedByInstrument))

  private final case class CompiledRule(matchCol: String => Boolean, op: TransformOp)

  private def compileRules(rules: Seq[ColumnTransformRule]): Seq[CompiledRule] =
    rules.flatMap {
      case ColumnTransformRule.Regex(pat, op) =>
        try Some(CompiledRule(new Regex(pat).pattern.asPredicate().test(_), op))
        catch case _: Exception => None
      case ColumnTransformRule.Column(name, op) =>
        val n = name.trim.toLowerCase
        Some(CompiledRule(_ == n, op))
    }

  private def applyRules(rules: Seq[CompiledRule], col: String, value: Double): Double =
    rules.find(_.matchCol(col)).map(r => applyOp(r.op, value)).getOrElse(value)

  private def applyOp(op: TransformOp, v: Double): Double =
    op match
      case TransformOp.Scale(f) => v * f
      case TransformOp.Log      => math.log(math.max(v, 1e-12))
      case TransformOp.Identity => v

  private def clip(v: Double, lo: Option[Double], hi: Option[Double]): Double =
    val a = lo.fold(v)(math.max(v, _))
    hi.fold(a)(math.min(a, _))
