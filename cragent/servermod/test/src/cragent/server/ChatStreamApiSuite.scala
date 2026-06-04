package cragent.server

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.graph.*
import cragent.openai.OpenAIClient
import cragent.run.{EventBus, RunService, RunStore}
import cragent.session.SessionStore
import cragent.stream.StreamEvents
import cragent.tool.ToolRegistry
import io.circe.parser.*
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.http.scaladsl.model.sse.ServerSentEvent
import org.apache.pekko.stream.OverflowStrategy
import org.apache.pekko.stream.scaladsl.{Sink, Source}
import org.scalatest.funsuite.AnyFunSuite

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.nio.file.Files
import scala.concurrent.Await
import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.duration.*

class ChatStreamApiSuite extends AnyFunSuite:

  test("chat stream API validates input and SSE writer emits thinking events") {
    given system: ActorSystem = ActorSystem("chat-stream-test")
    try
      given mat: org.apache.pekko.stream.Materializer = org.apache.pekko.stream.Materializer(system)
      val (queue, source) =
        Source.queue[ServerSentEvent](16, OverflowStrategy.dropHead).preMaterialize()
      val writer = new SseStreamWriter(queue)
      writer.writeThinking("stream thought", toolRound = 2, replace = true)
      val events = Await.result(source.take(1).runWith(Sink.seq), 5.seconds)
      assert(events.size == 1)
      assert(events.head.eventType.contains(StreamEvents.Thinking))
      val data = parse(events.head.data).getOrElse(fail("invalid sse json"))
      assert(data.hcursor.get[String]("content").contains("stream thought"))
      assert(data.hcursor.get[Int]("tool_round").contains(2))
      assert(data.hcursor.get[Boolean]("replace").contains(true))

      val port = HttpServer.allocatePort()
      val store = new RunStore()
      val eventsBus = new EventBus()
      val config = AgentConfig(apiKey = "test-key", stream = true)
      val client = new OpenAIClient(config)
      val registry = new ToolRegistry()
      val graphAgent = new GraphAgent(config, client, registry)
      val service = new RunService(store, eventsBus, graphAgent)
      val agent = new Agent(config, client, registry)
      val sessionDir = Files.createTempDirectory("cr-agent-chat-stream").toString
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
      val res = postJson(httpClient, s"http://127.0.0.1:$port/api/chat/stream", """{"message":""}""")
      assert(res.statusCode() == 400)
      val err = parse(res.body()).getOrElse(fail("invalid json"))
      assert(err.hcursor.get[String]("error").contains("message is required"))

      Await.result(binding.terminate(3.seconds), 5.seconds)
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

  private def postJson(client: HttpClient, url: String, body: String): HttpResponse[String] =
    client.send(
      HttpRequest.newBuilder()
        .uri(URI.create(url))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build(),
      HttpResponse.BodyHandlers.ofString(),
    )
