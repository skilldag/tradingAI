package cragent.server

import cragent.agent.Agent
import cragent.openai.OpenAIClient
import cragent.config.AgentConfig
import cragent.graph.NodePatch
import cragent.run.{EventBus, RunJson, RunService}
import cragent.session.SessionStore
import io.circe.*
import io.circe.parser.*
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.http.scaladsl.Http
import org.apache.pekko.http.scaladsl.model.*
import org.apache.pekko.http.scaladsl.model.headers.RawHeader
import org.apache.pekko.http.scaladsl.model.sse.ServerSentEvent
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.{ExceptionHandler, Route}
import org.apache.pekko.stream.{Materializer, OverflowStrategy}
import org.apache.pekko.stream.scaladsl.Source
import org.apache.pekko.http.scaladsl.marshalling.sse.EventStreamMarshalling.*

import java.nio.file.{Files, Paths}
import scala.concurrent.{ExecutionContext, Future}
import scala.concurrent.duration.*

final class HttpServer(
    runService: RunService,
    events: EventBus,
    port: Int,
    staticDir: String,
    agent: Option[Agent] = None,
    sessionStore: Option[SessionStore] = None,
    agentConfig: Option[AgentConfig] = None,
)(using system: ActorSystem):

  private given ec: ExecutionContext = system.dispatcher
  private given mat: Materializer = Materializer(system)

  def start(): Future[Http.ServerBinding] =
    Http().newServerAt("127.0.0.1", port).bind(routes)

  def startBackground(): Unit =
    start()
    Thread.sleep(50)

  def reviewUrl(runId: String): String = s"http://127.0.0.1:$port/runs/$runId/review"

  private val exceptionHandler = ExceptionHandler {
    case e: IllegalArgumentException =>
      complete(StatusCodes.BadRequest, errorJson(e.getMessage))
    case e: NoSuchElementException =>
      complete(StatusCodes.NotFound, errorJson(e.getMessage))
    case e: Exception =>
      complete(StatusCodes.InternalServerError, errorJson(e.getMessage))
  }

  private val routes: Route =
    handleExceptions(exceptionHandler) {
      apiRoutes ~ spaRoutes ~ staticRoutes
    }

  private val apiRoutes: Route =
    (agent, sessionStore, agentConfig) match
      case (Some(a), Some(s), Some(c)) =>
        val client = new OpenAIClient(c)
        pathPrefix("api") {
          ChatStreamRoutes.chatStreamRoute(a, s, c, client) ~
          SessionRoutes.sessionRoutes(s) ~
          pathPrefix("runs") {
            runsRoutes
          }
        }
      case _ =>
        pathPrefix("api" / "runs") {
          runsRoutes
        }

  private val runsRoutes: Route =
    pathEnd {
      post {
        entity(as[String]) { body =>
          val goal = parse(body)
            .flatMap(_.hcursor.get[String]("goal"))
            .getOrElse("")
          if goal.isEmpty then complete(StatusCodes.BadRequest, errorJson("goal is required"))
          else
            val run = runService.create(goal)
            complete(
              StatusCodes.Created,
              HttpEntity(
                ContentTypes.`application/json`,
                Json
                  .obj(
                    "id" -> Json.fromString(run.id),
                    "goal" -> Json.fromString(run.goal),
                    "state" -> Json.fromString(run.state.toString),
                    "url" -> Json.fromString(reviewUrl(run.id)),
                  )
                  .noSpaces,
              ),
            )
        }
      }
    } ~
    path(Segment / "events") { runId =>
      get {
        respondWithHeaders(RawHeader("Cache-Control", "no-cache")) {
          complete(eventStream(runId))
        }
      }
    } ~
    path(Segment / "plan") { runId =>
      patch {
        entity(as[String]) { body =>
          val nodes = parse(body).flatMap(_.hcursor.downField("nodes").as[List[Json]]).getOrElse(Nil)
          val patches = nodes.flatMap(parseNodePatch)
          val run = runService.updatePlan(runId, patches)
          complete(jsonEntity(RunJson.runToJson(run)))
        }
      }
    } ~
    path(Segment / "confirm") { runId =>
      post {
        complete(jsonEntity(RunJson.runToJson(runService.confirm(runId))))
      }
    } ~
    path(Segment / "replan") { runId =>
      post {
        complete(jsonEntity(RunJson.runToJson(runService.replan(runId))))
      }
    } ~
    path(Segment / "cancel") { runId =>
      post {
        complete(jsonEntity(RunJson.runToJson(runService.cancel(runId))))
      }
    } ~
    path(Segment / "nodes" / Segment / "retry") { (runId, nodeId) =>
      post {
        complete(jsonEntity(RunJson.runToJson(runService.retryNode(runId, nodeId))))
      }
    } ~
    path(Segment) { runId =>
      get {
        complete(jsonEntity(RunJson.runToJson(runService.get(runId))))
      }
    }

  private val spaRoutes: Route =
    pathPrefix("runs") {
      get {
        serveIndex()
      }
    }

  private val staticRoutes: Route =
    pathEndOrSingleSlash {
      get {
        serveIndex()
      }
    } ~
    extractUnmatchedPath { sub =>
      get {
        serveStatic(sub.toString)
      }
    }

  private def eventStream(runId: String): Source[ServerSentEvent, Any] =
    val (queue, source) =
      Source.queue[ServerSentEvent](256, OverflowStrategy.dropHead).preMaterialize()
    events.subscribe { event =>
      event.get("run_id").flatMap(_.asString).filter(_ == runId).foreach { _ =>
        queue.offer(ServerSentEvent(data = Json.fromFields(event).noSpaces))
      }
    }
    Source
      .single(ServerSentEvent(data = """{"connected":true}"""))
      .concat(source.keepAlive(15.seconds, () => ServerSentEvent(data = "")))

  private def parseNodePatch(json: Json): Option[NodePatch] =
    val c = json.hcursor
    for id <- c.get[String]("id").toOption
    yield NodePatch(
      id = id,
      title = c.get[String]("title").toOption,
      description = c.get[String]("description").toOption,
      dependencies = c.get[List[String]]("dependencies").toOption,
    )

  private def jsonEntity(json: Json): HttpResponse =
    HttpResponse(entity = HttpEntity(ContentTypes.`application/json`, json.noSpaces))

  private def errorJson(message: String): HttpEntity.Strict =
    HttpEntity(ContentTypes.`application/json`, Json.obj("error" -> Json.fromString(message)).noSpaces)

  private def serveIndex(): Route =
    val index = Paths.get(staticDir, "index.html")
    if Files.exists(index) then getFromFile(index.toFile)
    else complete(StatusCodes.NotFound, HttpEntity("UI not built. Run: make web-build"))

  private def serveStatic(path: String): Route =
    val file = Paths.get(staticDir, path.stripPrefix("/"))
    if Files.exists(file) && !Files.isDirectory(file) then getFromFile(file.toFile)
    else serveIndex()

object HttpServer:
  def allocatePort(): Int =
    val socket = new java.net.ServerSocket(0)
    try socket.getLocalPort
    finally socket.close()

  def resolveStaticDir(configDir: String): String =
    val candidates = List(
      configDir,
      s"${sys.props.getOrElse("user.dir", ".")}/web/dist",
    )
    candidates.find(p => Files.exists(Paths.get(p, "index.html"))).getOrElse(candidates.head)

  def openBrowser(url: String): Unit =
    try
      val os = sys.props.getOrElse("os.name", "").toLowerCase
      val cmd =
        if os.contains("mac") then List("open", url)
        else if os.contains("win") then List("cmd", "/c", "start", url)
        else List("xdg-open", url)
      new ProcessBuilder(cmd*).start()
    catch case _: Exception => ()
