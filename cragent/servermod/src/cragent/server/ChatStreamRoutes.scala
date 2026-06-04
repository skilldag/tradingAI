package cragent.server

import cragent.agent.Agent
import cragent.config.AgentConfig
import cragent.session.{SessionCompactionRunner, SessionStore, WorkingContext}
import io.circe.*
import io.circe.parser.*
import org.apache.pekko.http.scaladsl.model.*
import org.apache.pekko.http.scaladsl.model.headers.RawHeader
import org.apache.pekko.http.scaladsl.model.sse.ServerSentEvent
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.Route
import org.apache.pekko.http.scaladsl.marshalling.sse.EventStreamMarshalling.*
import org.apache.pekko.stream.{Materializer, OverflowStrategy}
import org.apache.pekko.stream.scaladsl.Source

import scala.concurrent.ExecutionContext
import scala.util.{Failure, Success}

object ChatStreamRoutes:
  private val baseSystem =
    "You are a helpful assistant with access to tools. Use tools when needed. When you have enough information, respond directly."

  def chatStreamRoute(
      agent: Agent,
      sessionStore: SessionStore,
      config: AgentConfig,
      client: cragent.openai.OpenAIClient,
  )(using
      ExecutionContext,
      Materializer,
  ): Route =
    path("chat" / "stream") {
      post {
        respondWithHeaders(RawHeader("Cache-Control", "no-cache")) {
          entity(as[String]) { body =>
            val cursor = parse(body).getOrElse(Json.obj()).hcursor
            val message = cursor.get[String]("message").getOrElse("")
            if message.isEmpty then complete(StatusCodes.BadRequest, errorJson("message is required"))
            else
              val session =
                cursor.get[String]("session_id").toOption
                  .flatMap(id => sessionStore.currentTree.sessions.find(_.id == id))
                  .getOrElse(sessionStore.activeSession)
              val working = WorkingContext.build(session, sessionStore.currentTree)
              val systemPrompt = s"$baseSystem\n\n${working.contextBlock}"

              val (queue, source) =
                Source.queue[ServerSentEvent](256, OverflowStrategy.dropHead).preMaterialize()
              val writer = new SseStreamWriter(queue)

              agent
                .runTurn(systemPrompt, message, working.recentMessages, Some(writer))
                .onComplete {
                  case Success((_, turnMessages)) =>
                    sessionStore.appendTurns(turnMessages)
                    SessionCompactionRunner.maybeSchedule(sessionStore, client, config)
                  case Failure(e) =>
                    writer.error(e.getMessage)
                    queue.fail(e)
                }

              complete(source)
          }
        }
      }
    }

  private def errorJson(message: String): HttpEntity.Strict =
    HttpEntity(ContentTypes.`application/json`, Json.obj("error" -> Json.fromString(message)).noSpaces)
