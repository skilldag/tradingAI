package crquant.script

/** CrQ 脚本 AST（Python 语法子集） */
enum CrqExpr:
  case LitInt(v: Int)
  case LitStr(v: String)
  case LitBool(v: Boolean)
  case Name(v: String)
  case Attr(base: CrqExpr, field: String)
  case Call(fn: CrqExpr, args: List[(Option[String], CrqExpr)])
  case Not(inner: CrqExpr)

enum CrqStmt:
  case Assign(target: CrqExpr, value: CrqExpr)
  case If(cond: CrqExpr, thenBody: List[CrqStmt], elseBody: List[CrqStmt])
  case Return(value: Option[CrqExpr])
  case Pass()
  case Expr(value: CrqExpr)

final case class CrqFunction(name: String, params: List[String], body: List[CrqStmt], line: Int)

final case class CrqModule(functions: Map[String, CrqFunction])

final case class CrqError(line: Int, col: Int, msg: String)

final case class CrqParseResult(module: Option[CrqModule], errors: List[CrqError])

final case class CrqValidateResult(ok: Boolean, errors: List[CrqError])
