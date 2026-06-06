package crquant.sdk

/** 白名单因子表达式 id — 委托 data.expr.FactorCatalog */
object SdkExprCatalog:

  val Allowed: Set[String] = crquant.data.expr.FactorCatalog.Allowed

  def parse(key: String): Either[String, String] =
    crquant.data.expr.FactorCatalog.parse(key)
