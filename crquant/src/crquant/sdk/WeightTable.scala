package crquant.sdk

import java.nio.file.{Files, Path}
import java.time.{LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter

/** 预计算权重表 — CSV: date,symbol,weight */
final class WeightTable private (private val byDay: Map[LocalDate, Map[Symbol, Double]]):

  def weightsOn(day: LocalDate): Option[Map[Symbol, Double]] =
    byDay.get(day)

  def nonEmpty: Boolean = byDay.nonEmpty

object WeightTable:

  private val D1 = DateTimeFormatter.ofPattern("yyyy-MM-dd")
  private val D2 = DateTimeFormatter.ofPattern("yyyyMMdd")

  def load(path: Path): Either[String, WeightTable] =
    if !Files.exists(path) then Left(s"weights file not found: $path")
    else
      try
        val lines = Files.readAllLines(path).toArray.map(_.toString).filter(l => l.nonEmpty && !l.startsWith("#"))
        if lines.isEmpty then Left("weights csv empty")
        else
          val rows = lines.drop(if lines.head.toLowerCase.contains("symbol") then 1 else 0)
          val parsed = rows.flatMap(parseRow).groupMap(_._1)(_._2)
          val normalized = parsed.map { case (d, pairs) =>
            val m = pairs.toMap
            val sum = m.values.sum
            val w = if sum > 1e-9 then m.map { case (s, v) => s -> v / sum } else m
            d -> w
          }
          Right(new WeightTable(normalized))
      catch case e: Exception => Left(e.getMessage)

  def loadRelative(dataRoot: Path, rel: String): Either[String, WeightTable] =
    load(dataRoot.resolve(rel.stripPrefix("/")))

  private def parseRow(line: String): Option[(LocalDate, (Symbol, Double))] =
    val parts = line.split(",").map(_.trim)
    if parts.length < 3 then None
    else
      parseDate(parts(0)).flatMap { d =>
        val sym = parts(1)
        parts(2).toDoubleOption.map(w => d -> (sym -> w))
      }

  private def parseDate(raw: String): Option[LocalDate] =
    val s = raw.trim
    if s.contains("-") then
      try Some(LocalDate.parse(s, D1)) catch case _: Exception => None
    else if s.length == 8 then
      try Some(LocalDate.parse(s, D2)) catch case _: Exception => None
    else None

  /** 从 Instant 交易日取 LocalDate（UTC） */
  def dayKey(instant: java.time.Instant): LocalDate =
    instant.atZone(ZoneOffset.UTC).toLocalDate
