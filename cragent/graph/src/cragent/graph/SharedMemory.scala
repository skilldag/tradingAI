package cragent.graph

import cragent.config.EnvLoader
import io.circe.Json

import java.time.Instant
import scala.collection.mutable

final case class NodeOutput(
    nodeId: String,
    title: String,
    output: String,
    data: Option[Map[String, Json]] = None,
    completedAt: Instant = Instant.now(),
)

final class SharedMemory(maxChars: Int = SharedMemory.defaultMaxChars):
  private val store = mutable.Map.empty[String, NodeOutput]

  def put(nodeId: String, output: NodeOutput): Unit = store(nodeId) = output
  def get(nodeId: String): Option[NodeOutput] = store.get(nodeId)
  def outputsForDependencies(deps: List[String]): List[NodeOutput] = deps.flatMap(store.get)

  def toPromptContext(deps: List[String]): String =
    val sb = new StringBuilder
    var remaining = maxChars
    var done = false
    deps.iterator.takeWhile(_ => !done).foreach { depId =>
      store.get(depId).foreach { entry =>
        val header = s"### ${entry.nodeId}: ${entry.title}\n"
        if remaining <= 0 then done = true
        else if header.length >= remaining then
          sb.append(header.take(remaining)).append("[truncated]")
          done = true
        else
          sb.append(header)
          remaining -= header.length
          val body = entry.output
          if body.length > remaining then
            sb.append(body.take(remaining)).append("[truncated]")
            done = true
          else
            sb.append(body).append("\n\n")
            remaining -= body.length + 2
      }
    }
    sb.toString

object SharedMemory:
  val DefaultMaxChars = 4000

  def defaultMaxChars: Int =
    EnvLoader.load().getOrElse("CR_AGENT_CONTEXT_MAX_CHARS", DefaultMaxChars.toString).toInt
