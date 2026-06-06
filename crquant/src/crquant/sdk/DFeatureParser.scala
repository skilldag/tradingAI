package crquant.sdk

object DFeatureParser:

  private val LagFieldPat = raw"^(open|high|low|close|volume)_(\d+)$$".r
  val MaxLag = 120

  final case class LagField(field: String, lag: Int)

  def parseLagField(name: String): Either[String, LagField] =
    name.trim.toLowerCase match
      case LagFieldPat(f, lagStr) =>
        val lag = lagStr.toInt
        if lag < 0 || lag > MaxLag then Left(s"lag out of range 0..$MaxLag: $name")
        else Right(LagField(f, lag))
      case _ => Left(s"unknown feature field: $name")
