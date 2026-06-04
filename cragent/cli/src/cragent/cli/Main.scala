package cragent.cli

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.graph.*
import cragent.openai.OpenAIClient
import cragent.run.{EventBus, RunService, RunState, RunStore}
import cragent.session.{SessionCompactionRunner, SessionStore, WorkingContext}
import cragent.tool.{EchoTool, ToolRegistry}
import org.apache.pekko.actor.ActorSystem

import scala.concurrent.Await
import scala.concurrent.duration.*
import scala.concurrent.ExecutionContext.Implicits.global
import scala.io.StdIn

object Main:
  private val Green = "\u001b[32m"
  private val Cyan = "\u001b[36m"
  private val Yellow = "\u001b[33m"
  private val Red = "\u001b[31m"
  private val Bold = "\u001b[1m"
  private val Reset = "\u001b[0m"
  private val Gray = "\u001b[90m"

  def main(args: Array[String]): Unit =
    val config = AgentConfig.fromEnv()
    val client = new OpenAIClient(config)
    val registry = new ToolRegistry()
    registry.register(new EchoTool())
    val agent = new Agent(config, client, registry)
    val graphAgent = new GraphAgent(config, client, registry)
    val sessionStore = new SessionStore()
    val runStore = new RunStore()
    val events = new EventBus()
    val runService = new RunService(runStore, events, graphAgent)
    subscribeRunEvents(events, sessionStore)

    printLogo()
    printHelp()

    var running = true
    while running do
      print(s"$Green◆$Reset $Bold cr-agent$Reset $Gray>$Reset ")
      System.out.flush()
      readInput() match
        case None =>
          println(s"\n${Gray}stdin closed; exiting.$Reset")
          running = false
        case Some(line) =>
          val input = line.trim
          if input.nonEmpty then
            input match
              case "help" | "h" | "?"       => printHelp()
              case "exit" | "quit" | "q"    =>
                println(s"$Gray bye$Reset")
                running = false
              case "memory show" =>
                printMemoryShow(sessionStore)
              case "profile show" =>
                printProfileShow(sessionStore)
              case "profile clear" =>
                sessionStore.clearUserContext()
                println(s"$Gray user context cleared$Reset")
              case s if s.startsWith("profile set ") =>
                sessionStore.updateUserContext(s.stripPrefix("profile set ").trim)
                println(s"$Gray user context updated$Reset")
              case s if s.startsWith("profile ") =>
                sessionStore.appendUserContext(s.stripPrefix("profile ").trim)
                println(s"$Gray user context appended$Reset")
              case "clear" | "/clear"       =>
                sessionStore.clearActive()
                println(s"$Gray new session started$Reset")
              case "graph" | "dag"          => runGraphDemo()
              case s if s.startsWith("plan run ") =>
                runPlanAuto(runService, s.stripPrefix("plan run ").trim)
              case s if s.startsWith("plan ") =>
                runPlanWithUi(runService, events, config, agent, sessionStore, s.stripPrefix("plan ").trim)
              case s if s.startsWith("/")   =>
                println(s"$Red unknown command: $input$Reset")
              case _ =>
                runChat(agent, sessionStore, config, client, input)

  private def runChat(agent: Agent, store: SessionStore, config: AgentConfig, client: OpenAIClient, input: String): Unit =
    try
      val session = store.activeSession
      val working = WorkingContext.build(session, store.currentTree)
      val baseSystem =
        "You are a helpful assistant with access to tools. Use tools when needed. When you have enough information, respond directly."
      val systemPrompt = s"$baseSystem\n\n${working.contextBlock}"

      val writer = if config.stream then Some(new CliStreamWriter()) else None
      val (result, turnMessages) = Await.result(
        agent.runTurn(systemPrompt, input, working.recentMessages, writer),
        Duration.Inf,
      )
      store.appendTurns(turnMessages)
      SessionCompactionRunner.maybeSchedule(store, client, config)
      if !config.stream then println(s"\n$result\n")
    catch
      case e: Exception =>
        println(s"$Red error: ${e.getMessage}$Reset")

  private def subscribeRunEvents(events: EventBus, sessionStore: SessionStore): Unit =
    events.subscribe { event =>
      event.get("type").flatMap(_.asString).foreach {
        case "node.completed" =>
          event.get("node_id").flatMap(_.asString).foreach { nodeId =>
            print(s"$Gray  ✓ $nodeId$Reset\n")
          }
        case "run.completed" =>
          val runId = event.get("run_id").flatMap(_.asString).getOrElse("")
          val goal = event.get("goal").flatMap(_.asString).getOrElse("")
          val outcome = event.get("text").flatMap(_.asString).getOrElse("completed")
          if runId.nonEmpty then sessionStore.recordPlan(runId, goal, outcome)
        case _ => ()
      }
    }

  private def runPlanWithUi(
      service: RunService,
      events: EventBus,
      config: AgentConfig,
      agent: Agent,
      sessionStore: SessionStore,
      goal: String,
  ): Unit =
    if goal.isEmpty then
      println(s"$Red plan requires a goal$Reset")
      return
    try
      println(s"$Gray→ starting plan run: $goal$Reset")
      val port = HttpServer.allocatePort()
      val staticDir = HttpServer.resolveStaticDir(config.staticDir)
      given system: ActorSystem = ActorSystem("cr-agent-server")
      val http = new HttpServer(
        service,
        events,
        port,
        staticDir,
        agent = Some(agent),
        sessionStore = Some(sessionStore),
        agentConfig = Some(config),
      )
      http.startBackground()
      val run = service.create(goal)
      val url = http.reviewUrl(run.id)
      println(s"$Green→ review plan: $url$Reset")
      println(s"$Gray  (server on port $port, confirm in browser)$Reset\n")
      HttpServer.openBrowser(url)
    catch
      case e: Exception =>
        println(s"$Red error: ${e.getMessage}$Reset")

  private def runPlanAuto(service: RunService, goal: String): Unit =
    if goal.isEmpty then
      println(s"$Red plan run requires a goal$Reset")
      return
    try
      println(s"$Gray→ planning and executing: $goal$Reset")
      val run = service.create(goal)
      waitForState(service, run.id, RunState.AwaitingConfirm)
      service.confirm(run.id)
      waitForState(service, run.id, RunState.Completed, alsoOk = Set(RunState.Error))
      service.get(run.id).summary.foreach(s => println(s"\n$s\n"))
    catch
      case e: Exception =>
        println(s"$Red error: ${e.getMessage}$Reset")

  private def waitForState(
      service: RunService,
      id: String,
      target: RunState,
      timeout: Duration = 120.seconds,
      alsoOk: Set[RunState] = Set.empty,
  ): Unit =
    val deadline = System.nanoTime() + timeout.toNanos
    while System.nanoTime() < deadline do
      val state = service.get(id).state
      if state == target || alsoOk.contains(state) then return
      if state == RunState.Cancelled then throw new RuntimeException("run cancelled")
      Thread.sleep(100)
    throw new RuntimeException(s"timeout waiting for $target")

  private def runGraphDemo(): Unit =
    println(s"$Gray→ building diamond DAG (A → B,C → D)$Reset")
    val graph = new ExecutionGraph()
    graph.addNode(Node(id = "A", title = "Read source files"))
    graph.addNode(Node(id = "B", title = "Map dependencies", dependencies = List("A")))
    graph.addNode(Node(id = "C", title = "Identify public API", dependencies = List("A")))
    graph.addNode(Node(id = "D", title = "Generate README draft", dependencies = List("B", "C")))
    graph.addDependencies(Map("B" -> List("A"), "C" -> List("A"), "D" -> List("B", "C")))

    val executor = new GraphExecutor()
    executor.registerHandler(
      NodeType.Task,
      new NodeHandler:
        override def execute(node: Node, context: GraphContext): NodeResult =
          NodeResult(success = true, output = s"[demo] ${node.title} done"),
    )
    val result = executor.execute(graph, GraphContext(graph))
    println(s"$Green✓ $Reset${result.completed}/${result.total} completed (${result.completionRate * 100}%)")

  private def printLogo(): Unit =
    println(s"$Cyan╭─────────────────────────────╮$Reset")
    println(s"$Cyan│  ${Bold}cr-agent$Reset$Cyan  —  Scala 3 Agent   │$Reset")
    println(s"$Cyan│  LLM + DAG task execution     │$Reset")
    println(s"$Cyan╰─────────────────────────────╯$Reset")
    println()

  private def printProfileShow(store: SessionStore): Unit =
    val ctx = store.currentTree.userContext.trim
    if ctx.isEmpty then println(s"$Gray (empty)$Reset")
    else println(ctx)

  private def printMemoryShow(store: SessionStore): Unit =
    val session = store.activeSession
    val working = WorkingContext.build(session, store.currentTree)
    val recentUsers = working.recentMessages.count(_.role == "user")
    println(s"$Gray--- context block ---$Reset")
    println(working.contextBlock)
    println(s"$Gray--- recent user turns: $recentUsers | compacting: ${session.compacting} ---$Reset")

  private def printHelp(): Unit =
    println(s"$Gray━━━ Commands ━━━$Reset")
    println(s"  $Green<text>$Reset           Chat with the agent")
    println(s"  $Yellow plan <goal>$Reset       Decompose → web review UI")
    println(s"  $Yellow plan run <goal>$Reset   Decompose → terminal execute")
    println(s"  $Cyan graph$Reset              Offline DAG demo")
    println(s"  $Gray profile <text>$Reset     Append user context (L3)")
    println(s"  $Gray profile set/show/clear$Reset  Manage user context")
    println(s"  $Gray memory show$Reset        Show injected session context")
    println(s"  $Gray clear$Reset            Start a new chat session")
    println(s"  $Gray help / ?$Reset          This help")
    println(s"  $Gray exit / quit$Reset       Quit")
    println(s"$Gray━━━━━━━━━━━━━━$Reset")
    println()

  private def readInput(): Option[String] =
    Option(System.console()).flatMap(c => Option(c.readLine())).orElse(Option(StdIn.readLine()))
