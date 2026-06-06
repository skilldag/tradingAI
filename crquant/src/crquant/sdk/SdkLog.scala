package crquant.sdk

import java.nio.file.{Files, Path}
import java.time.Instant
import java.time.format.DateTimeFormatter

/** SDK 策略日志 — 追加到 data/strategies/sdk.log */
object SdkLog:

  private val Ts = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")

  def write(dataRoot: Path, strategyId: String, msg: String, at: Instant = Instant.now()): Unit =
    val line = s"[${Ts.format(at.atZone(java.time.ZoneOffset.UTC))}] [$strategyId] $msg\n"
    val path = dataRoot.resolve("strategies/sdk.log")
    Files.createDirectories(path.getParent)
    Files.writeString(path, line, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)
