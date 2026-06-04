package cragent.openai

import java.io.{BufferedReader, InputStreamReader}
import java.nio.charset.StandardCharsets
import scala.annotation.tailrec

final case class SseEvent(data: String)

final class SseParser private (input: java.io.InputStream):
  private val reader =
    new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))
  private var closed = false

  def next(): Option[SseEvent] =
    if closed then None
    else readNextEvent()

  def close(): Unit =
    closed = true
    reader.close()

  @tailrec
  private def readNextEvent(dataLines: Vector[String] = Vector.empty): Option[SseEvent] =
    readLine() match
      case None =>
        if dataLines.nonEmpty then Some(SseEvent(dataLines.mkString("\n")))
        else None
      case Some(line) =>
        parseLine(line) match
          case LineKind.Empty =>
            if dataLines.nonEmpty then Some(SseEvent(dataLines.mkString("\n")))
            else readNextEvent()
          case LineKind.Comment =>
            readNextEvent(dataLines)
          case LineKind.Data(value) =>
            readNextEvent(dataLines :+ value)
          case LineKind.Other =>
            readNextEvent(dataLines)

  private def readLine(): Option[String] =
    if closed then None
    else Option(reader.readLine())

  private def parseLine(line: String): LineKind =
    if line.isEmpty then LineKind.Empty
    else if line.startsWith(":") then LineKind.Comment
    else
      val idx = line.indexOf(':')
      val (field, value) =
        if idx < 0 then (line, "")
        else (line.take(idx), line.drop(idx + 1).stripPrefix(" "))
      if field == "data" then LineKind.Data(value)
      else LineKind.Other

private enum LineKind:
  case Empty, Comment, Other
  case Data(value: String)

object SseParser:
  def apply(input: java.io.InputStream): SseParser = new SseParser(input)
