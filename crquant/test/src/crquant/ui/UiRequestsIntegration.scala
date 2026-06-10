package crquant.ui

import munit.FunSuite

class UiRequestsIntegration extends FunSuite:

  test("AgentChatRequest decodes escaped quotes and newlines") {
    val body =
      """{"message":"prefix\n# @param(id=\"m1\", name=\"initialize\")\nmore","scopeKey":"strategy:s1"}"""
    val req = UiRequests.decode[UiRequests.AgentChatRequest](body)
    assertEquals(
      req,
      Right(UiRequests.AgentChatRequest("prefix\n# @param(id=\"m1\", name=\"initialize\")\nmore", Some("strategy:s1"))),
    )
  }

  test("UiActionRequest applies defaults for optional fields") {
    val body = """{"action":"scan","topK":5,"lookbackDays":20}"""
    val req = UiRequests.decode[UiRequests.UiActionRequest](body)
    assertEquals(req.map(_.resolvedTopK), Right(5))
    assertEquals(req.map(_.resolvedFactorId), Right("momentum"))
    assertEquals(req.map(_.resolvedPool), Right("watchlist"))
  }

  test("PendingIdRequest decodes pendingId") {
    val body = """{"pendingId":"p_123"}"""
    assertEquals(
      UiRequests.decode[UiRequests.PendingIdRequest](body),
      Right(UiRequests.PendingIdRequest("p_123")),
    )
  }
