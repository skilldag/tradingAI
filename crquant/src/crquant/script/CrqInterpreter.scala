package crquant.script

/** 执行 CrQ 脚本 lifecycle 函数 */
object CrqInterpreter:

  def runInitialize(mod: CrqModule, ctx: PortfolioContext): Either[String, Unit] =
    runOptional(mod, "initialize", List("ctx"), List(ctx))

  def runBeforeTrading(mod: CrqModule, ctx: PortfolioContext): Either[String, Unit] =
    runOptional(mod, "before_trading", List("ctx"), List(ctx))

  def runHandleData(mod: CrqModule, ctx: PortfolioContext, data: ScriptBarData): Either[String, Unit] =
    runOptional(mod, "handle_data", List("ctx", "data"), List(ctx, data))

  private def runOptional(mod: CrqModule, name: String, paramNames: List[String], args: List[AnyRef]): Either[String, Unit] =
    mod.functions.get(name) match
      case None    => Right(())
      case Some(fn) =>
        if fn.params != paramNames then Left(s"$name 参数须为 (${paramNames.mkString(", ")})")
        else execBlock(fn.body, paramNames.lazyZip(args).toMap)

  private def execBlock(stmts: List[CrqStmt], env: Map[String, AnyRef]): Either[String, Unit] =
    val runner = ExecRunner(env)
    runner.run(stmts)

  private final class ExecRunner(private var env: Map[String, AnyRef]):
    private var returned = false

    def run(stmts: List[CrqStmt]): Either[String, Unit] =
      stmts.foreach { s =>
        if !returned then execStmt(s) match
          case Left(e)  => return Left(e)
          case Right(_) => ()
      }
      Right(())

    private def execStmt(stmt: CrqStmt): Either[String, Unit] =
      stmt match
        case CrqStmt.Pass() => Right(())
        case CrqStmt.Return(v) =>
          v.foreach(eval)
          returned = true
          Right(())
        case CrqStmt.Assign(CrqExpr.Name(name), value) =>
          eval(value).flatMap { v =>
            env = env + (name -> box(v))
            Right(())
          }
        case CrqStmt.Assign(CrqExpr.Attr(CrqExpr.Name("ctx"), field), value) =>
          val ctx = env("ctx").asInstanceOf[PortfolioContext]
          eval(value).flatMap { v =>
            ctx.setField(field, v).left.map(err => s"assign: $err")
          }
        case CrqStmt.Assign(_, _) =>
          Left("仅允许 ctx.field 赋值")
        case CrqStmt.If(cond, thenB, elseB) =>
          eval(cond).flatMap { v =>
            if isTruthy(v) then nested(thenB) else nested(elseB)
          }
        case CrqStmt.Expr(e) =>
          eval(e).map(_ => ())

    private def nested(stmts: List[CrqStmt]): Either[String, Unit] =
      val sub = ExecRunner(env)
      sub.run(stmts)

    private def isTruthy(v: Any): Boolean = v match
      case b: Boolean => b
      case _          => true

    private def eval(expr: CrqExpr): Either[String, Any] =
      expr match
        case CrqExpr.LitInt(v)   => Right(v)
        case CrqExpr.LitStr(v)   => Right(v)
        case CrqExpr.LitBool(v)  => Right(v)
        case CrqExpr.Name(n)     => env.get(n).toRight(s"未知变量: $n").map(unbox)
        case CrqExpr.Not(inner)  =>
          eval(inner).map(v => !isTruthy(v))
        case CrqExpr.Attr(CrqExpr.Name("ctx"), field) =>
          val ctx = env("ctx").asInstanceOf[PortfolioContext]
          field match
            case "pool"      => Right(ctx.pool)
            case "top_k"     => Right(ctx.topK)
            case "lookback"  => Right(ctx.lookback)
            case "rebalance" => Right(ctx.rebalance)
            case other       => Left(s"ctx 未知字段: $other")
        case CrqExpr.Attr(base, method) =>
          eval(base).flatMap {
            case r: ScriptRankResult if method == "top" => Right(r)
            case _                                      => Left(s"未知属性: $method")
          }
        case CrqExpr.Call(CrqExpr.Attr(CrqExpr.Name("ctx"), method), args) =>
          val ctx = env("ctx").asInstanceOf[PortfolioContext]
          method match
            case "is_rebalance_day" =>
              if args.nonEmpty then Left("is_rebalance_day 无参数")
              else Right(ctx.isRebalanceDay())
            case "rank" =>
              evalRankArgs(args, ctx).map { case (fid, lb) => ctx.rank(fid, lb) }
            case "rebalance_equal_weight" =>
              evalArgs(args).flatMap { a =>
                val syms = a.headOption.collect { case SymVec(v) => v }.getOrElse(Vector.empty)
                ctx.scheduleRebalance(syms)
                Right(())
              }
            case other => Left(s"ctx 未知方法: $other")
        case CrqExpr.Call(CrqExpr.Attr(base, "top"), args) =>
          eval(base).flatMap {
            case r: ScriptRankResult =>
              evalArgs(args).flatMap { a =>
                val k = a.headOption.flatMap(asInt).getOrElse(0)
                Right(SymVec(r.top(k)))
              }
            case _ => Left("top 需要 rank 结果")
          }
        case CrqExpr.Call(_, _) => Left("不允许的调用")

    private def evalRankArgs(args: List[(Option[String], CrqExpr)], ctx: PortfolioContext): Either[String, (String, Int)] =
      var factorId: Option[String] = None
      var lookback                   = ctx.lookback
      val res = args.foldLeft(Right(()) : Either[String, Unit]) { (acc, pair) =>
        acc.flatMap { _ =>
          eval(pair._2).flatMap { v =>
            pair._1 match
              case None =>
                v match
                  case s: String => factorId = Some(s); Right(())
                  case _         => Left("rank 第一个参数须为字符串")
              case Some("lookback") =>
                asInt(v).toRight("lookback 须为整数").map(lb => lookback = lb)
              case Some(other) => Left(s"rank 未知参数: $other")
          }
        }
      }
      res.flatMap(_ => factorId.toRight("rank 需要因子 id").map(fid => (fid, lookback)))

    private def evalArgs(args: List[(Option[String], CrqExpr)]): Either[String, List[Any]] =
      args.foldLeft(Right(Nil): Either[String, List[Any]]) { (acc, pair) =>
        acc.flatMap(list => eval(pair._2).map(v => list :+ v))
      }

    private def asInt(v: Any): Option[Int] = v match
      case i: Int => Some(i)
      case _      => None

  private final case class SymVec(symbols: Vector[String])

  private def box(v: Any): AnyRef = v match
    case r: ScriptRankResult => r
    case s: SymVec           => s
    case other               => other.asInstanceOf[AnyRef]

  private def unbox(v: AnyRef): Any = v

