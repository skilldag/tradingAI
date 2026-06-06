package crquant.actions

import java.time.Instant

enum PendingKind:
  case InitPool, SaveWatchlist, Scan, SaveStrategyScript, CreateUserStrategy

final case class PendingAction(
    id: String,
    kind: PendingKind,
    summary: String,
    payload: Map[String, String],
    createdAt: Instant = Instant.now(),
)
