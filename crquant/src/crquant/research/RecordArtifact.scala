package crquant.research

import java.nio.file.{Files, Path}
import java.time.LocalDate

/** T.record 持久化 — 对齐 BigQuant raw_perf 自定义列子集 */
object RecordArtifact:

  def append(
      dataRoot: Path,
      strategyId: String,
      date: LocalDate,
      values: Map[String, Double],
  ): Either[String, Path] =
    if values.isEmpty then Left("record: empty values")
    else
      try
        val dir  = dataRoot.resolve(s"research/records/$strategyId")
        Files.createDirectories(dir)
        val file = dir.resolve(s"$date.jsonl")
        val fields = values.toSeq.sortBy(_._1).map { case (k, v) => s""""$k":$v""" }.mkString(",")
        val line   = s"""{"date":"$date",$fields}"""
        val content =
          if Files.exists(file) then Files.readString(file) + line + "\n"
          else line + "\n"
        Files.writeString(file, content)
        Right(file)
      catch case e: Exception => Left(e.getMessage)
