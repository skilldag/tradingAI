package cragent.run

import scala.collection.mutable

final class RunStore:
  private val runs = mutable.Map.empty[String, RunModel]
  private val lock = new AnyRef

  def save(run: RunModel): Unit = lock.synchronized(runs(run.id) = run)
  def get(id: String): RunModel =
    lock.synchronized(runs.getOrElse(id, throw new NoSuchElementException(s"run not found: $id")))
  def getOption(id: String): Option[RunModel] = lock.synchronized(runs.get(id))
  def delete(id: String): Unit = lock.synchronized(runs.remove(id))
