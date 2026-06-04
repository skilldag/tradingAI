package crquant.optimize

import scala.jdk.CollectionConverters.*

object Timing:

  def timed[A](label: String)(block: => A): (A, Long) =
    val t0 = System.nanoTime()
    val r  = block
    val ms = (System.nanoTime() - t0) / 1_000_000L
    (r, ms)

  def gcSummary: String =
    val beans = java.lang.management.ManagementFactory.getGarbageCollectorMXBeans.asScala
    val total = beans.map(_.getCollectionTime).sum
    f"GC collection time: ${total}ms (${beans.size} collectors)"
