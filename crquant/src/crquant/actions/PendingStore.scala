package crquant.actions

import java.time.{Duration, Instant}
import java.util.UUID
import scala.collection.mutable

final class PendingStore(maxSize: Int = 5, ttl: Duration = Duration.ofMinutes(30)):
  private val items = mutable.LinkedHashMap.empty[String, PendingAction]

  def add(kind: PendingKind, summary: String, payload: Map[String, String]): PendingAction =
    expireOld()
    while items.size >= maxSize do items.remove(items.head._1)
    val p = PendingAction(UUID.randomUUID().toString.take(8), kind, summary, payload)
    items(p.id) = p
    p

  def get(id: String): Option[PendingAction] =
    expireOld()
    items.get(id)

  def remove(id: String): Boolean = items.remove(id).isDefined

  def list(): List[PendingAction] =
    expireOld()
    items.values.toList

  private def expireOld(): Unit =
    val cutoff = Instant.now().minus(ttl)
    items.filterInPlace((_, p) => p.createdAt.isAfter(cutoff))
