package crquant.script

/** 白名单 API 与 lifecycle 校验 */
object CrqValidator:

  private val Lifecycle = Set("initialize", "before_trading", "handle_data")

  private val CtxFields = Set("pool", "top_k", "lookback", "rebalance")

  private val CtxMethods =
    Set("rank", "is_rebalance_day", "rebalance_equal_weight")

  private val RankMethods = Set("top")

  private val Factors = Set("momentum")

  def validate(mod: CrqModule): CrqValidateResult =
    val errs = scala.collection.mutable.ListBuffer.empty[CrqError]
    if !mod.functions.contains("handle_data") then
      errs += CrqError(1, 1, "handle_data 必须定义")
    mod.functions.foreach { case (name, fn) =>
      if !Lifecycle.contains(name) then
        errs += CrqError(fn.line, 1, s"不允许的 def: $name")
      validateBody(fn.body, scala.collection.mutable.Set.from(fn.params.toSet), errs, fn.line)
    }
    CrqValidateResult(errs.isEmpty, errs.toList)

  private def validateBody(stmts: List[CrqStmt], locals: scala.collection.mutable.Set[String], errs: scala.collection.mutable.ListBuffer[CrqError], defLine: Int): Unit =
    stmts.foreach(validateStmt(_, locals, errs, defLine))

  private def validateStmt(stmt: CrqStmt, locals: scala.collection.mutable.Set[String], errs: scala.collection.mutable.ListBuffer[CrqError], defLine: Int): Unit =
    stmt match
      case CrqStmt.Assign(CrqExpr.Attr(CrqExpr.Name("ctx"), field), value) =>
        if !CtxFields.contains(field) then errs += CrqError(defLine, 1, s"ctx 不允许赋值: $field")
        validateExpr(value, locals, errs, defLine)
      case CrqStmt.Assign(CrqExpr.Name(name), value) =>
        validateExpr(value, locals, errs, defLine)
        locals.add(name)
      case CrqStmt.Assign(_, _) =>
        errs += CrqError(defLine, 1, "仅允许 ctx.field 或局部变量赋值")
      case CrqStmt.If(cond, thenB, elseB) =>
        validateExpr(cond, locals, errs, defLine)
        validateBody(thenB, locals.clone(), errs, defLine)
        validateBody(elseB, locals.clone(), errs, defLine)
      case CrqStmt.Return(v) => v.foreach(validateExpr(_, locals, errs, defLine))
      case CrqStmt.Pass()    => ()
      case CrqStmt.Expr(e)   => validateExpr(e, locals, errs, defLine)

  private def validateExpr(expr: CrqExpr, locals: scala.collection.mutable.Set[String], errs: scala.collection.mutable.ListBuffer[CrqError], line: Int): Unit =
    expr match
      case CrqExpr.LitInt(_) | CrqExpr.LitStr(_) | CrqExpr.LitBool(_) => ()
      case CrqExpr.Name(n) =>
        if !locals.contains(n) && n != "True" && n != "False" then
          errs += CrqError(line, 1, s"未知变量: $n")
      case CrqExpr.Attr(CrqExpr.Name("ctx"), field) =>
        if !CtxFields.contains(field) then errs += CrqError(line, 1, s"ctx 未知字段: $field")
      case CrqExpr.Attr(CrqExpr.Name(n), m) =>
        if locals.contains(n) && m == "top" then ()
        else errs += CrqError(line, 1, s"未知属性: $n.$m")
      case CrqExpr.Attr(CrqExpr.Attr(CrqExpr.Name("ctx"), f), m) =>
        if !CtxMethods.contains(m) then errs += CrqError(line, 1, s"ctx 未知方法: $m")
      case CrqExpr.Attr(base, m) =>
        base match
          case CrqExpr.Call(CrqExpr.Attr(CrqExpr.Name("ctx"), "rank"), _) =>
            if !RankMethods.contains(m) then errs += CrqError(line, 1, s"rank 未知方法: $m")
          case _ =>
            validateExpr(base, locals, errs, line)
            if !RankMethods.contains(m) then errs += CrqError(line, 1, s"未知属性: $m")
      case CrqExpr.Call(CrqExpr.Attr(CrqExpr.Name("ctx"), m), args) =>
        if !CtxMethods.contains(m) then errs += CrqError(line, 1, s"ctx 未知方法: $m")
        else if m == "rank" then validateRankCall(args, locals, errs, line)
        else args.foreach { case (_, a) => validateExpr(a, locals, errs, line) }
      case CrqExpr.Call(CrqExpr.Attr(base, m), args) =>
        if !RankMethods.contains(m) then errs += CrqError(line, 1, s"未知方法: $m")
        validateExpr(base, locals, errs, line)
        args.foreach { case (_, a) => validateExpr(a, locals, errs, line) }
      case CrqExpr.Call(CrqExpr.Name("data"), _) =>
        errs += CrqError(line, 1, "R1 不支持 data.* 调用")
      case CrqExpr.Call(_, _) =>
        errs += CrqError(line, 1, "不允许的函数调用")
      case CrqExpr.Not(inner) =>
        validateExpr(inner, locals, errs, line)

  private def validateRankCall(args: List[(Option[String], CrqExpr)], locals: scala.collection.mutable.Set[String], errs: scala.collection.mutable.ListBuffer[CrqError], line: Int): Unit =
    args.headOption match
      case Some((None, CrqExpr.LitStr(fid))) =>
        if !Factors.contains(fid) then errs += CrqError(line, 1, s"未注册因子: $fid")
      case _ =>
        errs += CrqError(line, 1, "rank 第一个参数须为因子 id 字符串")
    args.tail.foreach { case (_, a) => validateExpr(a, locals, errs, line) }

  def validateSource(source: String): (Option[CrqModule], CrqValidateResult) =
    CrqParser.parse(source) match
      case CrqParseResult(None, errs) =>
        (None, CrqValidateResult(false, errs))
      case CrqParseResult(Some(mod), parseErrs) if parseErrs.nonEmpty =>
        (None, CrqValidateResult(false, parseErrs))
      case CrqParseResult(Some(mod), _) =>
        val v = validate(mod)
        (Some(mod), v)
