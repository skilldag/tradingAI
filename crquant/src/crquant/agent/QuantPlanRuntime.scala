package crquant.agent

import cragent.config.EnvLoader
import cragent.graph.GraphAgent
import cragent.openai.OpenAIClient
import cragent.run.{EventBus, RunJson, RunService, RunStore}
import cragent.tool.ToolRegistry
import crquant.ui.UiBackend
import java.nio.file.Path

import scala.concurrent.ExecutionContext.Implicits.global
import scala.util.{Failure, Success, Try}

/** UC0：plan → 确认 → 图执行（与 QuantActions / pending 共用 Tool） */
object QuantPlanRuntime:

  private var root: Option[Path]  = None
  private var service: RunService = null.asInstanceOf[RunService]

  def isConfigured: Boolean = EnvLoader.load().getOrElse("CR_AGENT_API_KEY", "").nonEmpty

  def create(projectRoot: Path, goal: String): Either[String, String] =
    withService(projectRoot):
      val g = goal.trim
      if g.isEmpty then Left("goal 不能为空")
      else Right(RunJson.runToJson(service.create(g)).noSpaces)

  def get(runId: String): Either[String, String] =
    if service == null then Left("plan 未初始化")
    else Try(RunJson.runToJson(service.get(runId)).noSpaces).toEither.left.map(_.getMessage)

  def confirm(runId: String): Either[String, String] =
    if service == null then Left("plan 未初始化")
    else Try(RunJson.runToJson(service.confirm(runId)).noSpaces).toEither.left.map(_.getMessage)

  def cancel(runId: String): Either[String, String] =
    if service == null then Left("plan 未初始化")
    else Try(RunJson.runToJson(service.cancel(runId)).noSpaces).toEither.left.map(_.getMessage)

  def replan(runId: String): Either[String, String] =
    if service == null then Left("plan 未初始化")
    else Try(RunJson.runToJson(service.replan(runId)).noSpaces).toEither.left.map(_.getMessage)

  private def withService(projectRoot: Path)(f: => Either[String, String]): Either[String, String] =
    init(projectRoot) match
      case Left(msg) => Left(msg)
      case Right(_)  => f

  private def init(projectRoot: Path): Either[String, Unit] =
    if !isConfigured then Left("未配置 CR_AGENT_API_KEY（或 .env）")
    else
      synchronized:
        if root.contains(projectRoot) && service != null then Right(())
        else
          Try {
            val config = CrquantAgentConfig.load(stream = false, defaultMaxSteps = 20)
            val client = new OpenAIClient(config)
            val registry = new ToolRegistry()
            CrquantTools.register(registry, UiBackend.actions(projectRoot))
            val graphAgent = new GraphAgent(config, client, registry)
            service = new RunService(new RunStore(), new EventBus(), graphAgent)
            root = Some(projectRoot)
          } match
            case Success(_)    => Right(())
            case Failure(ex)   => Left(ex.getMessage)
