package crquant.sdk

import scala.util.matching.Regex

/** derivedFeatureExtractor 表达式 AST（v2: shift / 字面量 / 括号 / *） */
enum DerivedExpr:
  case Col(name: String)
  case Lit(value: Double)
  case BinOp(op: String, left: DerivedExpr, right: DerivedExpr)
  case Rank(inner: DerivedExpr)
  case Shift(col: String, periods: Int)

object MDerivedExprParser:

  private val NumPat: Regex = "^-?[0-9]+(\\.[0-9]+)?$".r

  def parse(expr: String): Either[String, DerivedExpr] =
    val raw = expr.trim
    if raw.isEmpty then Left("empty derived expr")
    else parseExpr(stripOuterParens(raw.toLowerCase))

  def columnName(expr: String): String =
    expr.trim.toLowerCase.replace(" ", "")

  private def stripOuterParens(s: String): String =
    var cur = s.trim
    while cur.startsWith("(") && cur.endsWith(")") && matchingParens(cur) do
      cur = cur.substring(1, cur.length - 1).trim
    cur

  private def matchingParens(s: String): Boolean =
    var depth    = 0
    var closedAt = -1
    s.zipWithIndex.foreach { case (c, i) =>
      if c == '(' then depth += 1
      else if c == ')' then
        depth -= 1
        if depth == 0 then closedAt = i
    }
    closedAt == s.length - 1

  private def parseExpr(s: String): Either[String, DerivedExpr] =
    if s.startsWith("rank(") && s.endsWith(")") then
      parseExpr(s.drop(5).dropRight(1)).map(DerivedExpr.Rank.apply)
    else if s.startsWith("shift(") && s.endsWith(")") then
      parseShiftArgs(s.drop(6).dropRight(1))
    else parseAddSub(s)

  private def parseShiftArgs(inner: String): Either[String, DerivedExpr] =
    val parts = inner.split(',').map(_.trim).filter(_.nonEmpty).toList
    parts match
      case col :: periods :: Nil =>
        periods.toIntOption match
          case Some(n) if n >= 0 => Right(DerivedExpr.Shift(col, n))
          case _                  => Left(s"invalid shift periods: $inner")
      case _ => Left(s"invalid shift expr: shift($inner)")

  private def parseAddSub(s: String): Either[String, DerivedExpr] =
    splitTop(s, "+").toList match
      case Nil          => Left(s"invalid expr: $s")
      case head :: Nil  => parseMinus(head)
      case head :: tail =>
        tail.foldLeft(parseMinus(head)) { (accE, part) =>
          accE.flatMap(l => parseMinus(part).map(r => DerivedExpr.BinOp("+", l, r)))
        }

  private def parseMinus(s: String): Either[String, DerivedExpr] =
    splitTop(s, "-").toList match
      case Nil          => Left(s"invalid expr: $s")
      case head :: Nil  => parseMulDiv(head)
      case head :: tail =>
        tail.foldLeft(parseMulDiv(head)) { (accE, part) =>
          accE.flatMap(l => parseMulDiv(part).map(r => DerivedExpr.BinOp("-", l, r)))
        }

  private def parseMulDiv(s: String): Either[String, DerivedExpr] =
    splitTop(s, "*").toList match
      case Nil          => Left(s"invalid expr: $s")
      case head :: Nil  => parseTermDiv(head)
      case head :: tail =>
        tail.foldLeft(parseTermDiv(head)) { (accE, part) =>
          accE.flatMap(l => parseTermDiv(part).map(r => DerivedExpr.BinOp("*", l, r)))
        }

  private def parseTermDiv(s: String): Either[String, DerivedExpr] =
    splitTop(s, "/").toList match
      case Nil          => Left(s"invalid expr: $s")
      case head :: Nil  => parsePrimary(head)
      case head :: tail =>
        tail.foldLeft(parsePrimary(head)) { (accE, part) =>
          accE.flatMap(l => parsePrimary(part).map(r => DerivedExpr.BinOp("/", l, r)))
        }

  private def parsePrimary(s: String): Either[String, DerivedExpr] =
    val t = stripOuterParens(s.trim)
    if t.startsWith("rank(") && t.endsWith(")") then parseExpr(t)
    else if t.startsWith("shift(") && t.endsWith(")") then parseExpr(t)
    else if t.startsWith("(") && t.endsWith(")") then parseExpr(t)
    else
      NumPat.findFirstMatchIn(t) match
        case Some(_) => Right(DerivedExpr.Lit(t.toDouble))
        case None    => Right(DerivedExpr.Col(t))

  private def splitTop(s: String, op: String): Array[String] =
    val buf   = new StringBuilder
    var depth = 0
    val out   = scala.collection.mutable.ArrayBuffer.empty[String]
    s.foreach { c =>
      if c == '(' then
        depth += 1
        buf.append(c)
      else if c == ')' then
        depth -= 1
        buf.append(c)
      else if depth == 0 && c.toString == op then
        out += buf.toString.trim
        buf.clear()
      else buf.append(c)
    }
    if buf.nonEmpty then out += buf.toString.trim
    out.toArray.filter(_.nonEmpty)
