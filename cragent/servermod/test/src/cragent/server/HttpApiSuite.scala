package cragent.server

import cragent.config.AgentConfig
import cragent.graph.*
import cragent.openai.OpenAIClient
import cragent.run.{EventBus, RunService, RunState, RunStore}
import cragent.tool.ToolRegistry
import io.circe.*
import io.circe.parser.*
import org.apache.pekko.actor.ActorSystem
import org.scalatest.funsuite.AnyFunSuite

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import scala.concurrent.ExecutionContext.Implicits.global

class HttpApiSuite extends AnyFunSuite:

  test("serves REST API for run lifecycle") {
    val store = new RunStore()
    val events = new EventBus()
    val config = AgentConfig(apiKey = "test-key")
    val client = new OpenAIClient(config)
    val registry = new ToolRegistry()
    val graphAgent = new GraphAgent(config, client, registry)

    val planProvider: String => (TaskPlan, ExecutionGraph) = goal =>
      val plan = TaskPlan(goal = goal, tasks = List(PlannedTask(id = "t1", title = "Step 1", description = "")))
      val graph = new ExecutionGraph()
      graph.addNode(Node(id = "t1", title = "Step 1"))
      graph.planningState = PlanningState.PlanValidation
      (plan, graph)

    val handlerFactory: () => NodeHandler = () =>
      new NodeHandler:
        override def execute(node: Node, context: GraphContext): NodeResult =
          NodeResult(success = true, output = "ok")

    val service = new RunService(
      store,
      events,
      graphAgent,
      planProvider = Some(planProvider),
      handlerFactory = Some(handlerFactory),
    )

    val port = HttpServer.allocatePort()
    given system: ActorSystem = ActorSystem("http-api-test")
    try
      val http = new HttpServer(service, events, port, staticDir = "/tmp/cr-agent-no-ui")
      val binding = scala.concurrent.Await.result(http.start(), scala.concurrent.duration.Duration(5, "seconds"))
      waitForServer(port)

      val httpClient = HttpClient.newHttpClient()
      val createRes = postJson(httpClient, s"http://127.0.0.1:$port/api/runs", """{"goal":"test api"}""")
      assert(createRes.statusCode() == 201)
      val runId = parse(createRes.body()).flatMap(_.hcursor.get[String]("id")).getOrElse(fail("missing run id"))

      waitForRunState(store, runId, RunState.AwaitingConfirm)

      val confirmRes = postJson(httpClient, s"http://127.0.0.1:$port/api/runs/$runId/confirm", "")
      assert(confirmRes.statusCode() == 200)

      waitForRunState(store, runId, RunState.Completed)

      val finalRes = getJson(httpClient, s"http://127.0.0.1:$port/api/runs/$runId")
      val finalJson = parse(finalRes.body()).getOrElse(fail("invalid json"))
      assert(finalJson.hcursor.get[String]("state").contains("completed"))
      assert(
        finalJson.hcursor.downField("graph").downField("nodes").downArray
          .get[String]("state")
          .contains("completed"),
      )

      scala.concurrent.Await.result(binding.terminate(scala.concurrent.duration.Duration(3, "seconds")), scala.concurrent.duration.Duration(5, "seconds"))
    finally system.terminate()
  }

  private def waitForServer(port: Int, timeoutMs: Long = 3000): Unit =
    val deadline = System.currentTimeMillis() + timeoutMs
    var up = false
    while System.currentTimeMillis() < deadline && !up do
      try
        val s = new java.net.Socket("127.0.0.1", port)
        s.close()
        up = true
      catch case _: Exception => Thread.sleep(50)
    if !up then fail("server not up")

  private def waitForRunState(store: RunStore, id: String, target: RunState, timeoutMs: Long = 5000): Unit =
    val deadline = System.currentTimeMillis() + timeoutMs
    var found = false
    while System.currentTimeMillis() < deadline && !found do
      if store.get(id).state == target then found = true
      else Thread.sleep(50)
    if !found then fail(s"timeout waiting for $target")

  private def postJson(client: HttpClient, url: String, body: String): HttpResponse[String] =
    client.send(
      HttpRequest.newBuilder()
        .uri(URI.create(url))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build(),
      HttpResponse.BodyHandlers.ofString(),
    )

  private def getJson(client: HttpClient, url: String): HttpResponse[String] =
    client.send(
      HttpRequest.newBuilder().uri(URI.create(url)).GET().build(),
      HttpResponse.BodyHandlers.ofString(),
    )
