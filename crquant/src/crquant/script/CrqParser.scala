package crquant.script

/** 按行缩进解析 CrQ Python 子集 */
object CrqParser:

  private final case class SrcLine(indent: Int, text: String, lineNo: Int)

  def parse(source: String): CrqParseResult =
    try
      val lines = physicalLines(source)
      val (funcs, rest) = parseTopLevel(lines)
      if rest.nonEmpty then
        val l = rest.head
        CrqParseResult(None, List(CrqError(l.lineNo, 1, "unexpected line outside def")))
      else CrqParseResult(Some(CrqModule(funcs)), Nil)
    catch case e: CrqParseException => CrqParseResult(None, List(e.toError))

  // ==================== 行预处理 ====================

  private def physicalLines(source: String): Vector[SrcLine] =
    source.replace("\r\n", "\n").split("\n", -1).toVector.zipWithIndex.flatMap { (raw, idx) =>
      val lineNo = idx + 1
      val t      = raw.trim
      if t.isEmpty || t.startsWith("#") then None
      else Some(SrcLine(raw.takeWhile(_ == ' ').length, t, lineNo))
    }

  private def parseTopLevel(lines: Vector[SrcLine]): (Map[String, CrqFunction], Vector[SrcLine]) =
    val funcs = scala.collection.mutable.Map.empty[String, CrqFunction]
    var i     = 0
    while i < lines.length do
      val l = lines(i)
      if !l.text.startsWith("def ") then throw CrqParseException(l.lineNo, 1, "expected top-level def")
      val (fn, next) = parseFunction(lines, i)
      if funcs.contains(fn.name) then throw CrqParseException(fn.line, 1, s"duplicate def: ${fn.name}")
      funcs(fn.name) = fn
      i = next
    (funcs.toMap, Vector.empty)

  private def parseFunction(lines: Vector[SrcLine], start: Int): (CrqFunction, Int) =
    val head = lines(start)
    val m    = """def\s+(\w+)\s*\(([^)]*)\)\s*:""".r
    val (name, params) = m.findFirstMatchIn(head.text) match
      case None         => throw CrqParseException(head.lineNo, 1, "invalid def syntax")
      case Some(mt)     =>
        val ps = mt.group(2).split(",").map(_.trim).filter(_.nonEmpty).toList
        (mt.group(1), ps)
    val (body, next) = parseBlock(lines, start + 1, head.indent)
    (CrqFunction(name, params, body, head.lineNo), next)

  private def parseBlock(lines: Vector[SrcLine], start: Int, parentIndent: Int): (List[CrqStmt], Int) =
    if start >= lines.length || lines(start).indent <= parentIndent then (Nil, start)
    else
      val blockIndent = lines(start).indent
      val stmts       = Vector.newBuilder[CrqStmt]
      var i           = start
      while i < lines.length && lines(i).indent >= blockIndent do
        val (stmt, next) = parseStmt(lines, i, blockIndent)
        stmts += stmt
        i = next
      (stmts.result().toList, i)

  private def parseStmt(lines: Vector[SrcLine], start: Int, blockIndent: Int): (CrqStmt, Int) =
    val l = lines(start)
    if l.indent != blockIndent then throw CrqParseException(l.lineNo, 1, "indent mismatch")
    if l.text == "pass" then (CrqStmt.Pass(), start + 1)
    else if l.text.startsWith("return") then
      val v = l.text.stripPrefix("return").trim
      (CrqStmt.Return(if v.isEmpty then None else Some(parseExpr(v, l.lineNo))), start + 1)
    else if l.text.startsWith("if ") then parseIf(lines, start, blockIndent)
    else if l.text.contains("=") && !l.text.contains("==") then
      val eq = l.text.indexOf('=')
      val lhs = l.text.substring(0, eq).trim
      val rhs = l.text.substring(eq + 1).trim
      (CrqStmt.Assign(parseExpr(lhs, l.lineNo), parseExpr(rhs, l.lineNo)), start + 1)
    else
      (CrqStmt.Expr(parseExpr(l.text, l.lineNo)), start + 1)

  private def parseIf(lines: Vector[SrcLine], start: Int, blockIndent: Int): (CrqStmt, Int) =
    val l    = lines(start)
    val cond = l.text.stripPrefix("if ").stripSuffix(":").trim
    val (thenB, i1) = parseBlock(lines, start + 1, blockIndent)
    if i1 < lines.length && lines(i1).text.startsWith("elif ") then
      val (elifS, i2) = parseIf(lines, i1, blockIndent)
      (CrqStmt.If(parseExpr(cond, l.lineNo), thenB, List(elifS)), i2)
    else if i1 < lines.length && lines(i1).text == "else:" then
      val (elseB, i2) = parseBlock(lines, i1 + 1, blockIndent)
      (CrqStmt.If(parseExpr(cond, l.lineNo), thenB, elseB), i2)
    else
      (CrqStmt.If(parseExpr(cond, l.lineNo), thenB, Nil), i1)

  // ==================== 表达式（单行） ====================

  private def parseExpr(text: String, lineNo: Int): CrqExpr =
    val t = text.trim
    if t.startsWith("not ") then CrqExpr.Not(parseExpr(t.stripPrefix("not ").trim, lineNo))
    else if t == "True"  then CrqExpr.LitBool(true)
    else if t == "False" then CrqExpr.LitBool(false)
    else if t.startsWith("\"") && t.endsWith("\"") then CrqExpr.LitStr(t.substring(1, t.length - 1))
    else if t.forall(c => c.isDigit || c == '-') then CrqExpr.LitInt(t.toInt)
    else parseCallChain(t, lineNo)

  private def parseCallChain(text: String, lineNo: Int): CrqExpr =
    val paren = text.indexOf('(')
    if paren < 0 then parseAttrChain(text, lineNo)
    else
      val fn   = text.substring(0, paren).trim
      val inner = text.substring(paren + 1, text.lastIndexOf(')')).trim
      val base  = parseAttrChain(fn, lineNo)
      CrqExpr.Call(base, parseCallArgs(inner, lineNo))

  private def parseAttrChain(text: String, lineNo: Int): CrqExpr =
    val parts = text.split("\\.").toList
    parts match
      case Nil        => throw CrqParseException(lineNo, 1, "empty expression")
      case h :: rest  =>
        var e: CrqExpr = CrqExpr.Name(h)
        rest.foreach(p => e = CrqExpr.Attr(e, p))
        e

  private def parseCallArgs(inner: String, lineNo: Int): List[(Option[String], CrqExpr)] =
    if inner.isEmpty then Nil
    else
      splitArgs(inner).map { part =>
        val eq = part.indexOf('=')
        if eq > 0 && !part.substring(0, eq).contains('"') then
          (Some(part.substring(0, eq).trim), parseExpr(part.substring(eq + 1).trim, lineNo))
        else (None, parseExpr(part.trim, lineNo))
      }

  private def splitArgs(s: String): List[String] =
    val out   = Vector.newBuilder[String]
    val buf   = StringBuilder()
    var depth = 0
    var inStr = false
    s.foreach { c =>
      if c == '"' then inStr = !inStr
      if !inStr && c == '(' then depth += 1
      if !inStr && c == ')' then depth -= 1
      if c == ',' && depth == 0 && !inStr then
        out += buf.toString()
        buf.clear()
      else buf.append(c)
    }
    if buf.nonEmpty then out += buf.toString()
    out.result().toList

  private final class CrqParseException(line: Int, col: Int, msg: String) extends Exception(msg):
    def toError: CrqError = CrqError(line, col, msg)
