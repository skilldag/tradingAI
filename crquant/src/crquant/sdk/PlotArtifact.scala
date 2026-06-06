package crquant.sdk

import io.circe.{Json, parser}
import io.circe.syntax.*
import io.circe.generic.auto.*
import java.nio.file.{Files, Path}
import java.time.{Instant, LocalDate, ZoneOffset}
import java.time.format.DateTimeFormatter
import scala.jdk.CollectionConverters.*

final case class PlotSeries(name: String, dates: Vector[String], values: Vector[Double])

final case class PlotArtifact(
    title: String,
    series: Vector[PlotSeries],
    createdAt: String,
    schemaVersion: Int = 1,
)

final case class PlotArtifactV2(
    title: String,
    strategyId: String,
    runId: Option[String],
    highcharts: Json,
    createdAt: String,
    schemaVersion: Int = 2,
)

final case class PlotMeta(
    file: String,
    title: String,
    createdAt: String,
    schemaVersion: Int,
)

object PlotArtifact:

  private val Ts           = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
  private val SafeFileName = "^[a-zA-Z0-9_.-]+\\.json$".r

  def isSafeFileName(name: String): Boolean =
    SafeFileName.matches(name) && !name.contains("..")

  def write(
      dataRoot: Path,
      strategyId: String,
      title: String,
      dates: Seq[LocalDate],
      values: Seq[Double],
      seriesName: String,
  ): Either[String, Path] =
    if dates.length != values.length then Left("plot: dates and values length mismatch")
    else if dates.isEmpty then Left("plot: empty series")
    else
      try
        val ymd = dates.map(d => f"${d.getYear}%04d${d.getMonthValue}%02d${d.getDayOfMonth}%02d")
        val artifact = PlotArtifact(
          title = title,
          series = Vector(PlotSeries(seriesName, ymd.toVector, values.toVector)),
          createdAt = Instant.now().atZone(ZoneOffset.UTC).toString,
        )
        writeJson(dataRoot, strategyId, artifact.asJson.spaces2)
      catch case e: Exception => Left(e.getMessage)

  def writeHighcharts(
      dataRoot: Path,
      strategyId: String,
      title: String,
      highcharts: Json,
      runId: Option[String] = None,
  ): Either[String, Path] =
    try
      val artifact = PlotArtifactV2(
        title = title,
        strategyId = strategyId,
        runId = runId,
        highcharts = highcharts,
        createdAt = Instant.now().atZone(ZoneOffset.UTC).toString,
      )
      writeJson(dataRoot, strategyId, artifact.asJson.spaces2)
    catch case e: Exception => Left(e.getMessage)

  def list(dataRoot: Path, strategyId: String): Either[String, Vector[PlotMeta]] =
    try
      val dir = dataRoot.resolve(s"strategies/plots/$strategyId")
      if !Files.isDirectory(dir) then Right(Vector.empty)
      else
        val metas = Files.list(dir).iterator().asScala.toSeq
          .filter(p => p.toString.endsWith(".json"))
          .map { p =>
            val file = p.getFileName.toString
            val raw  = Files.readString(p)
            parseMeta(file, raw)
          }
          .sortBy(_.createdAt).reverse
        Right(metas.toVector)
    catch case e: Exception => Left(e.getMessage)

  def read(dataRoot: Path, strategyId: String, fileName: String): Either[String, String] =
    if !isSafeFileName(fileName) then Left("plot: invalid file name")
    else
      try
        val path = dataRoot.resolve(s"strategies/plots/$strategyId/$fileName")
        if !Files.isRegularFile(path) then Left("plot: file not found")
        else Right(Files.readString(path))
      catch case e: Exception => Left(e.getMessage)

  private def parseMeta(file: String, raw: String): PlotMeta =
    parser.parse(raw).toOption.flatMap { json =>
      val c = json.hcursor
      val title = c.downField("title").as[String].toOption.getOrElse(file)
      val createdAt = c.downField("createdAt").as[String].toOption.getOrElse("")
      val schema = c.downField("schemaVersion").as[Int].toOption.getOrElse(1)
      Some(PlotMeta(file, title, createdAt, schema))
    }.getOrElse(PlotMeta(file, file, "", 1))

  private def writeJson(dataRoot: Path, strategyId: String, body: String): Either[String, Path] =
    val dir = dataRoot.resolve(s"strategies/plots/$strategyId")
    Files.createDirectories(dir)
    val now  = Instant.now().atZone(ZoneOffset.UTC)
    val base = Ts.format(now)
    val file = uniqueFile(dir, s"$base.json", n => dir.resolve(f"$base-$n%03d.json"))
    Files.writeString(file, body)
    Right(file)

  private def uniqueFile(dir: Path, first: String, alt: Int => Path): Path =
    val p = dir.resolve(first)
    if !Files.exists(p) then p
    else
      (1 to 999).map(alt).find(p => !Files.exists(p)).getOrElse(alt(999))
