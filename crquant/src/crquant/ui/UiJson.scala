package crquant.ui

object UiJson:

  def field(json: String, key: String): Option[String] =
    val pat = s""""$key"\\s*:\\s*"([^"]*)"""".r
    pat.findFirstMatchIn(json).map(_.group(1))
      .orElse:
        val num = s""""$key"\\s*:\\s*(\\d+)""".r
        num.findFirstMatchIn(json).map(_.group(1))

  def intField(json: String, key: String): Option[Int] =
    field(json, key).flatMap(_.toIntOption)

  def esc(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
