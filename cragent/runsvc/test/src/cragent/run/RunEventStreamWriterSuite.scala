package cragent.run

import io.circe.Json
import org.scalatest.funsuite.AnyFunSuite

import scala.collection.mutable

class RunEventStreamWriterSuite extends AnyFunSuite:

  test("RunEventStreamWriter publishes thinking events") {
    val events = new EventBus()
    val received = mutable.ListBuffer[Map[String, Json]]()
    events.subscribe(ev => received += ev)
    val w = new RunEventStreamWriter("run_1", events)
    w.writeThinking("decompose goal", 0, replace = true)
    assert(received.exists(_.get("type").flatMap(_.asString).contains("thinking")))
  }
