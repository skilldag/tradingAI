package crquant.sdk

object MDerivedEval:

  def evalRow(features: Map[String, Double], expr: DerivedExpr): Option[Double] =
    expr match
      case DerivedExpr.Col(name) =>
        features.get(name).filter(v => !v.isNaN)
      case DerivedExpr.Lit(value) =>
        Some(value)
      case DerivedExpr.BinOp(op, l, r) =>
        for
          a <- evalRow(features, l)
          b <- evalRow(features, r)
          v <- binOp(op, a, b)
        yield v
      case DerivedExpr.Rank(inner) =>
        evalRow(features, inner)
      case DerivedExpr.Shift(_, _) =>
        None

  def applyDerived(
      input: FeaturePanel,
      features: Seq[String],
  ): Either[String, FeaturePanel] =
    val parsed = features.map(e => MDerivedExprParser.parse(e).map(e -> _))
    parsed.collectFirst { case Left(err) => err } match
      case Some(err) => Left(err)
      case None =>
        val specs = parsed.collect { case Right(p) => p }
        var panel: Either[String, FeaturePanel] = Right(input)
        specs.foreach { case (raw, ex) =>
          panel = panel.flatMap { p =>
            ex match
              case DerivedExpr.Shift(col, periods) =>
                val out = MDerivedExprParser.columnName(raw)
                MShift.shiftColumn(p, col, periods, Some(out))
              case other =>
                val col = MDerivedExprParser.columnName(raw)
                val rows = p.rows.map { row =>
                  var feats = row.features
                  evalRow(feats, other).foreach(v => feats = feats.updated(col, v))
                  row.copy(features = feats)
                }
                Right(FeaturePanel(rows, p.groupedByInstrument))
          }
        }
        panel

  private def binOp(op: String, a: Double, b: Double): Option[Double] =
    op match
      case "+" => Some(a + b)
      case "-" => Some(a - b)
      case "*" => Some(a * b)
      case "/" => if b == 0.0 then None else Some(a / b)
      case _   => None
