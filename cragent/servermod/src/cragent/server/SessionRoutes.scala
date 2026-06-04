package cragent.server

import cragent.session.{SessionStore, WorkingContext}
import io.circe.*
import io.circe.parser.*
import org.apache.pekko.http.scaladsl.model.*
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.Route

object SessionRoutes:
  def sessionRoutes(sessionStore: SessionStore): Route =
    pathPrefix("session") {
      path("context") {
        get {
          complete(contextJson(sessionStore))
        }
      } ~
      path("profile") {
        patch {
          entity(as[String]) { body =>
            val text = parse(body).flatMap(_.hcursor.get[String]("user_context")).getOrElse("")
            sessionStore.updateUserContext(text)
            complete(contextJson(sessionStore))
          }
        }
      } ~
      path("profile" / "append") {
        post {
          entity(as[String]) { body =>
            val text = parse(body).flatMap(_.hcursor.get[String]("text")).getOrElse("")
            if text.trim.isEmpty then complete(StatusCodes.BadRequest, errorJson("text is required"))
            else
              sessionStore.appendUserContext(text)
              complete(contextJson(sessionStore))
          }
        }
      }
    }

  def contextJson(store: SessionStore): HttpResponse =
    val session = store.activeSession
    val tree = store.currentTree
    val working = WorkingContext.build(session, tree)
    val json = Json.obj(
      "userContext" -> Json.fromString(tree.userContext),
      "summary" -> Json.fromString(session.summary),
      "recentTurnCount" -> Json.fromInt(working.recentMessages.count(_.role == "user")),
      "contextBlock" -> Json.fromString(working.contextBlock),
      "compacting" -> Json.fromBoolean(session.compacting),
    )
    HttpResponse(entity = HttpEntity(ContentTypes.`application/json`, json.noSpaces))

  private def errorJson(message: String): HttpEntity.Strict =
    HttpEntity(ContentTypes.`application/json`, Json.obj("error" -> Json.fromString(message)).noSpaces)
