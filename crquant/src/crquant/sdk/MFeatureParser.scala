package crquant.sdk

import crquant.data.expr.FactorCatalog

/** generalFeatureExtractor 特征字符串解析 */
object MFeatureParser:

  private val RatioPat = raw"^([a-z]+)_(\d+)/([a-z]+)_(\d+)$$".r

  enum FeatureReq:
    case Lag(name: String)
    case Factor(id: String)
    case Ratio(name: String, num: LagSpec, den: LagSpec)

  final case class LagSpec(field: String, lag: Int)

  def parse(feature: String): Either[String, FeatureReq] =
    val f = feature.trim.toLowerCase
    f match
      case RatioPat(f1, l1, f2, l2) =>
        Right(FeatureReq.Ratio(s"${f1}_${l1}/${f2}_$l2", LagSpec(f1, l1.toInt), LagSpec(f2, l2.toInt)))
      case other =>
        DFeatureParser.parseLagField(other) match
          case Right(lf) => Right(FeatureReq.Lag(s"${lf.field}_${lf.lag}"))
          case Left(_) =>
            FactorCatalog.parse(other).map(FeatureReq.Factor.apply)
