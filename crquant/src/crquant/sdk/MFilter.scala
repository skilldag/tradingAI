package crquant.sdk

import java.time.LocalDate

/** M.filter — 简单表达式过滤面板 */
object MFilter:

  private enum Op:
    case Gt, Gte, Lt, Lte, Eq

  private sealed trait Cond
  private final case class NumCond(field: String, op: Op, value: Double) extends Cond
  private final case class DateCond(op: Op, value: LocalDate) extends Cond

  def filterFeature(panel: FeaturePanel, expr: String): Either[String, FeaturePanel] =
    parse(expr).map { clauses =>
      val rows = panel.rows.filter(row => clauses.forall(evalFeature(row, _)))
      FeaturePanel(rows, panel.groupedByInstrument)
    }

  def filterHistory(panel: HistoryPanel, expr: String): Either[String, HistoryPanel] =
    parse(expr).map { clauses =>
      val rows = panel.rows.filter(row => clauses.forall(evalHistory(row, _)))
      HistoryPanel(rows, panel.groupedByInstrument)
    }

  private def evalFeature(row: FeatureRow, c: Cond): Boolean =
    c match
      case DateCond(op, d)     => compareDate(row.date, op, d)
      case NumCond(field, op, v) =>
        row.features.get(field).exists(x => !x.isNaN && compareNum(x, op, v))

  private def evalHistory(row: HistoryRow, c: Cond): Boolean =
    c match
      case DateCond(op, d)     => compareDate(row.date, op, d)
      case NumCond(field, op, v) =>
        row.values.get(field).exists(x => !x.isNaN && compareNum(x, op, v))

  private def compareNum(v: Double, op: Op, target: Double): Boolean =
    op match
      case Op.Gt  => v > target
      case Op.Gte => v >= target
      case Op.Lt  => v < target
      case Op.Lte => v <= target
      case Op.Eq  => v == target

  private def compareDate(d: LocalDate, op: Op, target: LocalDate): Boolean =
    op match
      case Op.Gt  => d.isAfter(target)
      case Op.Gte => !d.isBefore(target)
      case Op.Lt  => d.isBefore(target)
      case Op.Lte => !d.isAfter(target)
      case Op.Eq  => d == target

  private def parse(expr: String): Either[String, Vector[Cond]] =
    val parts = expr.split("""(?i)\s+and\s+""", -1).map(_.trim.toLowerCase).filter(_.nonEmpty)
    if parts.isEmpty then Left(s"empty filter expr: $expr")
    else collectAll(parts.toVector.map(parsePart))

  private def parsePart(part: String): Either[String, Vector[Cond]] =
    val datePat = raw"""^date\s*(>=|<=|>|<|==)\s*"?(\d{4}-\d{2}-\d{2})"?$$""".r
    val numPat  = raw"""^([a-z0-9_./]+)\s*(>=|<=|>|<|==)\s*(-?\d+(?:\.\d+)?)$$""".r
    part match
      case datePat(op, ds) =>
        Right(Vector(DateCond(parseOp(op), LocalDate.parse(ds))))
      case numPat(field, op, num) =>
        Right(Vector(NumCond(field, parseOp(op), num.toDouble)))
      case _ => Left(s"unsupported filter expr: $part")

  private def parseOp(s: String): Op =
    s match
      case ">"  => Op.Gt
      case ">=" => Op.Gte
      case "<"  => Op.Lt
      case "<=" => Op.Lte
      case "==" => Op.Eq
      case _    => Op.Eq

  private def collectAll(xs: Vector[Either[String, Vector[Cond]]]): Either[String, Vector[Cond]] =
    xs.foldLeft(Right(Vector.empty[Cond]): Either[String, Vector[Cond]]) { (acc, n) =>
      acc.flatMap(a => n.map(a ++ _))
    }
