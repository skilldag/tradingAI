package crquant.ui

import cragent.session.SessionStore

object AgentSessionHolder:
  val store: SessionStore = new SessionStore()
