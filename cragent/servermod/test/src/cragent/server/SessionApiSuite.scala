package cragent.server

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.graph.*
import cragent.openai.OpenAIClient
import cragent.run.{EventBus, RunService, RunStore}
import cragent.session.SessionStore
import cragent.tool.ToolRegistry
import io.circe.parser.*
import org.apache.pekko.actor.ActorSystem
import org.scalatest.funsuite.AnyFunSuite

import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.net.URI
import java.nio.file.Files
import scala.concurrent.Await
import scala.concurrent.duration.*
import scala.concurrent.ExecutionContext.Implicits.global

class SessionApiSuite extends AnyFunSuite:

  test("session context and profile HTTP endpoints") {
    given system: ActorSystem = ActorSystem("session-api-test")
    try
      val port = HttpServer.allocatePort()
      val store = new RunStore()
      val eventsBus = new EventBus()
      val config = AgentConfig(apiKey = "test-key")
      val client = new OpenAIClient(config)
      val registry = new ToolRegistry()
      val graphAgent = new GraphAgent(config, client, registry)
      val service = new RunService(store, eventsBus, graphAgent)
      val agent = new Agent(config, client, registry)
      val sessionDir = Files.createTempDirectory("cr-agent-session-api").toString
      val sessionStore = new SessionStore(sessionDir)

      val http = new HttpServer(
        service,
        eventsBus,
        port,
        staticDir = "/tmp/cr-agent-no-ui",
        agent = Some(agent),
        sessionStore = Some(sessionStore),
        agentConfig = Some(config),
      )
      val binding = Await.result(http.start(), 5.seconds)
      waitForServer(port)

      val httpClient = HttpClient.newHttpClient()
      val ctxRes = httpClient.send(
        HttpRequest.newBuilder().uri(URI.create(s"http://127.0.0.1:$port/api/session/context")).GET().build(),
        HttpResponse.BodyHandlers.ofString(),
      )
      assert(ctxRes.statusCode() == 200)
      val ctx = parse(ctxRes.body()).getOrElse(fail("invalid json"))
      assert(ctx.hcursor.get[String]("contextBlock").exists(_.contains("Session Context")))

      val patchRes = httpClient.send(
        HttpRequest.newBuilder()
          .uri(URI.create(s"http://127.0.0.1:$port/api/session/profile"))
          .header("Content-Type", "application/json")
          .method("PATCH", HttpRequest.BodyPublishers.ofString("""{"user_context":"cli user"}"""))
          .build(),
        HttpResponse.BodyHandlers.ofString(),
      )
      assert(patchRes.statusCode() == 200)
      val patched = parse(patchRes.body()).getOrElse(fail("invalid json"))
      assert(patched.hcursor.get[String]("userContext").contains("cli user"))

      val appendOk = httpClient.send(
        HttpRequest.newBuilder()
          .uri(URI.create(s"http://127.0.0.1:$port/api/session/profile/append"))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString("""{"text":"more"}"""))
          .build(),
        HttpResponse.BodyHandlers.ofString(),
      )
      assert(appendOk.statusCode() == 200)
      val appended = parse(appendOk.body()).getOrElse(fail("invalid json"))
      assert(appended.hcursor.get[String]("userContext").exists(_.contains("more")))

      Await.result(binding.terminate(3.seconds), 5.seconds)
    finally system.terminate()
  }

  private def waitForServer(port: Int, timeoutMs: Long = 3000): Unit =
    val deadline = System.currentTimeMillis() + timeoutMs
    while System.currentTimeMillis() < deadline do
      try
        val res = HttpClient.newHttpClient().send(
          HttpRequest.newBuilder().uri(URI.create(s"http://127.0.0.1:$port/api/session/context")).GET().build(),
          HttpResponse.BodyHandlers.discarding(),
        )
        if res.statusCode() == 200 then return
      catch case _: Exception => ()
      Thread.sleep(50)
    fail(s"server on port $port did not start")
