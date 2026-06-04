package crquant.live

import crquant.data.Tick

/** 固定容量 tick 环形缓冲 */
final class TickRingBuffer(capacity: Int):

  require(capacity > 0)

  private val buf = Array.ofDim[Tick](capacity)
  private var size = 0
  private var head = 0

  def append(tick: Tick): Unit =
    buf(head) = tick
    head = (head + 1) % capacity
    if size < capacity then size += 1

  def latest: Option[Tick] =
    if size == 0 then None
    else Some(buf((head - 1 + capacity) % capacity))

  def toVector: Vector[Tick] =
    if size == 0 then Vector.empty
    else if size < capacity then buf.take(size).toVector
    else
      val tail = buf.slice(head, capacity)
      val wrap = buf.slice(0, head)
      tail.toVector ++ wrap.toVector
