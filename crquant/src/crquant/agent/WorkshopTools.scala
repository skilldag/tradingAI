package crquant.agent

import cragent.message.ExecutionResult
import cragent.tool.*
import crquant.workshop.{EngineRegistry, StrategyTemplates, StrategyCompiler, WorkshopJson}
import io.circe.Json
import java.nio.file.Path

/** 策略工坊 Agent Tools */
object WorkshopTools:

  def register(registry: ToolRegistry, root: Path): Unit =
    registry.register(new EngineCapabilitiesTool())
    registry.register(new ValidateStrategySpecTool(root))
    registry.register(new ListStrategyTemplatesTool())

// ==================== 只读 ====================

private final class EngineCapabilitiesTool extends Tool:
  def name = "crquant_engine_capabilities"
  def description =
    "Return engine capabilities: registered factors, timing strategies, UC actions, data paths. Call before suggesting or validating any strategy."
  def parameters = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    ExecutionResult(success = true, output = EngineRegistry.capabilitiesJson)

private final class ListStrategyTemplatesTool extends Tool:
  def name = "crquant_list_strategy_templates"
  def description = "List built-in strategy templates (each uses only registered factor/timing ids)."
  def parameters = ToolParameters()

  def execute(args: Map[String, Json]): ExecutionResult =
    ExecutionResult(success = true, output = StrategyTemplates.templatesJson)

private final class ValidateStrategySpecTool(root: Path) extends Tool:
  def name = "crquant_validate_strategy_spec"
  def description =
    "Validate StrategySpec JSON against engine registry and pool data; returns block status and UC2/UC3/UC4 params."
  def parameters = ToolParameters(
    properties = Map(
      "spec" -> ToolParameterProperty("string", "StrategySpec JSON with name, selection, timing"),
    ),
    required = List("spec"),
  )

  def execute(args: Map[String, Json]): ExecutionResult =
    val raw = args.get("spec").flatMap(_.asString).getOrElse("")
    WorkshopJson.parseSpec(raw) match
      case Left(msg) =>
        ExecutionResult(success = false, error = Some(msg))
      case Right(spec) =>
        val pool = WorkshopJson.poolFromRoot(root)
        val out  = StrategyCompiler.compileJson(spec, pool)
        ExecutionResult(success = true, output = out)
