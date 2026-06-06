package crquant.agent

import cragent.message.ExecutionResult
import cragent.tool.*
import crquant.actions.{PendingKind, QuantActions}
import crquant.script.{CrqValidator, SourceKind, StrategySourceStore}
import crquant.sdk.{ScalaScriptSession, SdkRegistry}
import io.circe.Json

/** 策略脚本 Agent Tools（.sc 优先，CrQ fallback） */
object ScriptTools:

  def register(registry: ToolRegistry, qa: QuantActions, root: java.nio.file.Path): Unit =
    registry.register(new ScriptApiTool())
    registry.register(new ReadStrategyScriptTool(root))
    registry.register(new ValidateStrategyScriptTool())
    registry.register(new ProposeStrategyScriptTool(qa))

private final class ScriptApiTool extends Tool:
  def name        = "crquant_script_api"
  def description = "Return strategy SDK API docs: M/D/T namespaces (BigQuant-style), factors, and .sc example templates."
  def parameters  = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    ExecutionResult(success = true, output = SdkRegistry.apiDocJson)

private final class ReadStrategyScriptTool(root: java.nio.file.Path) extends Tool:
  def name = "crquant_read_strategy_script"
  def description = "Read current user strategy script (.sc or .crq) for a built-in strategy id."
  def parameters = ToolParameters(
    properties = Map("strategyId" -> ToolParameterProperty("string", "Built-in strategy id e.g. momentum_top10")),
    required = List("strategyId"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val id = args.get("strategyId").flatMap(_.asString).getOrElse("")
    StrategySourceStore.read(root, id) match
      case Left(err) => ExecutionResult(success = false, error = Some(err))
      case Right((src, kind)) =>
        val ext = if kind == SourceKind.Scala then "sc" else "crq"
        ExecutionResult(success = true, output = s"""{"strategyId":"$id","sourceKind":"$ext","source":${escJson(src)}}""")

private final class ValidateStrategyScriptTool extends Tool:
  def name = "crquant_validate_strategy_script"
  def description = "Validate strategy script (.sc compiles or .crq parses); returns valid flag and errors."
  def parameters = ToolParameters(
    properties = Map("source" -> ToolParameterProperty("string", "Full script text")),
    required = List("source"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val src = args.get("source").flatMap(_.asString).getOrElse("")
    val kind = StrategySourceStore.detectKind(src)
    val (valid, errs) = kind match
      case SourceKind.Scala =>
        ScalaScriptSession.validate(src) match
          case Right(_)  => (true, Nil)
          case Left(msg) => (false, List(msg))
      case SourceKind.Crq =>
        val (_, v) = CrqValidator.validateSource(src)
        (v.ok, v.errors.map(e => s"L${e.line}:${e.msg}"))
    val errJson = errs.map(e => s""""${escPlain(e)}"""").mkString("[", ",", "]")
    ExecutionResult(success = true, output = s"""{"valid":$valid,"sourceKind":"${if kind == SourceKind.Scala then "sc" else "crq"}","errors":$errJson}""")

private final class ProposeStrategyScriptTool(qa: QuantActions) extends Tool:
  def name = "crquant_propose_strategy_script"
  def description = "Propose writing/overwriting a strategy script (.sc preferred); user must confirm in UI."
  def parameters = ToolParameters(
    properties = Map(
      "strategyId" -> ToolParameterProperty("string", "Built-in strategy id"),
      "source"     -> ToolParameterProperty("string", "Full validated script"),
      "summary"    -> ToolParameterProperty("string", "Short summary for pending card"),
    ),
    required = List("strategyId", "source", "summary"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val id  = args.get("strategyId").flatMap(_.asString).getOrElse("")
    val src = args.get("source").flatMap(_.asString).getOrElse("")
    val sum = args.get("summary").flatMap(_.asString).getOrElse("更新策略脚本")
    val kind = StrategySourceStore.detectKind(src)
    val valid = kind match
      case SourceKind.Scala => ScalaScriptSession.validate(src).isRight
      case SourceKind.Crq   => CrqValidator.validateSource(src)._2.ok
    if !valid then
      ExecutionResult(success = false, error = Some("脚本校验失败"))
    else
      val p = qa.propose(
        PendingKind.SaveStrategyScript,
        Map("strategyId" -> id, "source" -> src),
        sum,
      )
      ExecutionResult(success = true, output = s"""{"pendingId":"${p.id}","strategyId":"$id"}""")

private def escJson(s: String): String =
  "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

private def escPlain(s: String): String =
  s.replace("\\", "\\\\").replace("\"", "\\\"")
