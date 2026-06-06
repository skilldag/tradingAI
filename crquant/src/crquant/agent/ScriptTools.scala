package crquant.agent

import cragent.message.ExecutionResult
import cragent.tool.*
import crquant.actions.{PendingKind, QuantActions}
import crquant.script.{StrategySourceStore, UserStrategyStore}
import crquant.sdk.{ScalaScriptSession, SdkRegistry}
import io.circe.Json

/** 策略脚本 Agent Tools（.sc SDK） */
object ScriptTools:

  def register(registry: ToolRegistry, qa: QuantActions, root: java.nio.file.Path): Unit =
    registry.register(new ScriptApiTool())
    registry.register(new ReadStrategyScriptTool(root))
    registry.register(new ValidateStrategyScriptTool())
    registry.register(new ProposeStrategyScriptTool(qa, root))
    registry.register(new ProposeCreateUserStrategyTool(qa, root))

private final class ScriptApiTool extends Tool:
  def name        = "crquant_script_api"
  def description = "Return strategy SDK API docs: M/D/T namespaces (BigQuant-style), factors, starter template, and .sc example."
  def parameters  = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    ExecutionResult(success = true, output = SdkRegistry.apiDocJson)

private final class ReadStrategyScriptTool(root: java.nio.file.Path) extends Tool:
  def name = "crquant_read_strategy_script"
  def description = "Read current strategy script (.sc) for a built-in or user strategy id."
  def parameters = ToolParameters(
    properties = Map("strategyId" -> ToolParameterProperty("string", "Strategy id e.g. momentum_top10 or my_momentum")),
    required = List("strategyId"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val id = args.get("strategyId").flatMap(_.asString).getOrElse("")
    if !StrategySourceStore.knownIds(root).contains(id) then
      ExecutionResult(success = false, error = Some(s"unknown strategy id: $id"))
    else
      StrategySourceStore.read(root, id) match
        case Left(err) => ExecutionResult(success = false, error = Some(err))
        case Right(src) =>
          ExecutionResult(success = true, output = s"""{"strategyId":"$id","sourceKind":"sc","source":${escJson(src)}}""")

private final class ValidateStrategyScriptTool extends Tool:
  def name = "crquant_validate_strategy_script"
  def description = "Validate strategy script (.sc compiles); returns valid flag and errors."
  def parameters = ToolParameters(
    properties = Map("source" -> ToolParameterProperty("string", "Full script text")),
    required = List("source"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val src = args.get("source").flatMap(_.asString).getOrElse("")
    val (valid, errs) =
      if !StrategySourceStore.isScalaSource(src) then
        (false, List("策略脚本须为 Scala SDK（.sc），需 import crquant.sdk"))
      else
        ScalaScriptSession.validate(src) match
          case Right(_)  => (true, Nil)
          case Left(msg) => (false, List(msg))
    val errJson = errs.map(e => s""""${escPlain(e)}"""").mkString("[", ",", "]")
    ExecutionResult(success = true, output = s"""{"valid":$valid,"sourceKind":"sc","errors":$errJson}""")

private final class ProposeStrategyScriptTool(qa: QuantActions, root: java.nio.file.Path) extends Tool:
  def name = "crquant_propose_strategy_script"
  def description = "Propose writing/overwriting a strategy script (.sc); user must confirm in UI."
  def parameters = ToolParameters(
    properties = Map(
      "strategyId" -> ToolParameterProperty("string", "Built-in or user strategy id"),
      "source"     -> ToolParameterProperty("string", "Full validated script"),
      "summary"    -> ToolParameterProperty("string", "Short summary for pending card"),
    ),
    required = List("strategyId", "source", "summary"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val id  = args.get("strategyId").flatMap(_.asString).getOrElse("")
    val src = args.get("source").flatMap(_.asString).getOrElse("")
    val sum = args.get("summary").flatMap(_.asString).getOrElse("更新策略脚本")
    if !StrategySourceStore.knownIds(root).contains(id) then
      ExecutionResult(success = false, error = Some(s"unknown strategy id: $id"))
    else
      val valid =
        StrategySourceStore.isScalaSource(src) && ScalaScriptSession.validate(src).isRight
      if !valid then
        ExecutionResult(success = false, error = Some("脚本校验失败"))
      else
        val p = qa.propose(
          PendingKind.SaveStrategyScript,
          Map("strategyId" -> id, "source" -> src),
          sum,
        )
        ExecutionResult(success = true, output = s"""{"pendingId":"${p.id}","strategyId":"$id"}""")

private final class ProposeCreateUserStrategyTool(qa: QuantActions, root: java.nio.file.Path) extends Tool:
  def name = "crquant_propose_create_strategy"
  def description = "Propose creating a new user strategy with initial .sc script; user must confirm in UI."
  def parameters = ToolParameters(
    properties = Map(
      "strategyId" -> ToolParameterProperty("string", "New strategy id (lowercase, a-z0-9_)"),
      "title"      -> ToolParameterProperty("string", "Display title"),
      "source"     -> ToolParameterProperty("string", "Full validated script"),
      "summary"    -> ToolParameterProperty("string", "Short summary for pending card"),
    ),
    required = List("strategyId", "title", "source", "summary"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val id    = args.get("strategyId").flatMap(_.asString).getOrElse("")
    val title = args.get("title").flatMap(_.asString).getOrElse("")
    val src   = args.get("source").flatMap(_.asString).getOrElse("")
    val sum   = args.get("summary").flatMap(_.asString).getOrElse("创建用户策略")
    val dataRoot = root.resolve("data")
    UserStrategyStore.validateNewId(id, dataRoot) match
      case Left(err) => ExecutionResult(success = false, error = Some(err))
      case Right(_)  =>
        val valid =
          StrategySourceStore.isScalaSource(src) && ScalaScriptSession.validate(src).isRight
        if !valid then
          ExecutionResult(success = false, error = Some("脚本校验失败"))
        else
          val p = qa.propose(
            PendingKind.CreateUserStrategy,
            Map("strategyId" -> id, "title" -> title, "source" -> src),
            sum,
          )
          ExecutionResult(success = true, output = s"""{"pendingId":"${p.id}","strategyId":"$id"}""")

private def escJson(s: String): String =
  "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

private def escPlain(s: String): String =
  s.replace("\\", "\\\\").replace("\"", "\\\"")
