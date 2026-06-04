package crquant.live

/** 告警输出（默认日志；Telegram 等 TODO） */
trait AlertSink:
  def alert(message: String): Unit

object LogAlertSink extends AlertSink:
  def alert(message: String): Unit =
    System.err.println(s"[crquant-alert] $message")
