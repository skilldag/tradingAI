package crquant.sdk

import crquant.data.DataHub
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.security.MessageDigest

object Mcached:

  def apply(
      namespace: String,
      params: Map[String, String],
  )(compute: => Either[String, ModuleData[FeaturePanel]]): Either[String, ModuleData[FeaturePanel]] =
    cacheRoot match
      case None => compute
      case Some(root) =>
        val file = cacheFile(root, namespace, params)
        if Files.exists(file) then
          FeaturePanelCodec.decode(Files.readString(file)).map(ModuleData.apply)
        else
          compute.flatMap { md =>
            writeCache(file, md.data).map(_ => md)
          }

  private def cacheRoot: Option[Path] =
    DataHub.bound.map(_.dataRoot)

  private def cacheFile(root: Path, namespace: String, params: Map[String, String]): Path =
    val hash = paramHash(params)
    root.resolve(s"sdk-cache/$namespace/$hash.json")

  private def paramHash(params: Map[String, String]): String =
    val json = params.toSeq.sortBy(_._1).map { case (k, v) => k -> v }.asJson.noSpaces
    val md   = MessageDigest.getInstance("SHA-256")
    md.digest(json.getBytes("UTF-8")).map(b => f"$b%02x").mkString

  private def writeCache(file: Path, panel: FeaturePanel): Either[String, Unit] =
    try
      Files.createDirectories(file.getParent)
      Files.writeString(file, FeaturePanelCodec.encode(panel))
      Right(())
    catch case e: Exception => Left(e.getMessage)
