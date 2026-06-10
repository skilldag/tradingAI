package crquant.ui

import io.circe.*
import io.circe.generic.semiauto.*

object UiRequests:

  def decode[A: Decoder](body: String): Either[String, A] =
    io.circe.parser.decode[A](body).left.map(_.getMessage)

  final case class AgentChatRequest(message: String, scopeKey: Option[String] = None)

  object AgentChatRequest:
    given Decoder[AgentChatRequest] = deriveDecoder

  final case class PendingIdRequest(pendingId: String)

  object PendingIdRequest:
    given Decoder[PendingIdRequest] = deriveDecoder

  final case class UiActionRequest(
      action: String,
      topK: Option[Int] = None,
      lookbackDays: Option[Int] = None,
      factorId: Option[String] = None,
      symbol: Option[String] = None,
      asOf: Option[String] = None,
      pool: Option[String] = None,
  ):
    def resolvedTopK: Int = topK.getOrElse(5)
    def resolvedLookbackDays: Int = lookbackDays.getOrElse(20)
    def resolvedFactorId: String = factorId.getOrElse("momentum")
    def resolvedSymbol: String = symbol.getOrElse("000001")
    def resolvedAsOf: String = asOf.getOrElse("")
    def resolvedPool: String = pool.filter(!_.isBlank).getOrElse("watchlist")

  object UiActionRequest:
    given Decoder[UiActionRequest] = deriveDecoder

  final case class PlanApiRequest(
      action: String,
      goal: Option[String] = None,
      runId: Option[String] = None,
  )

  object PlanApiRequest:
    given Decoder[PlanApiRequest] = deriveDecoder

  final case class ScopeKeyRequest(scopeKey: String)

  object ScopeKeyRequest:
    given Decoder[ScopeKeyRequest] = deriveDecoder
