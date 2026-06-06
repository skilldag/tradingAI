package crquant.sdk

import crquant.data.Bar

/** 撮合价 / 成交量 / 可交易性 — M.trade Wave 2 */
object TradeExecution:

  def execPrice(bar: Bar, side: OrderSide, buyField: BarField, sellField: BarField): Double =
    barFieldValue(bar, side match
      case OrderSide.Buy  => buyField
      case OrderSide.Sell => sellField
    )

  def isTradable(bar: Bar): Boolean =
    !bar.open.isNaN && !bar.close.isNaN && !bar.high.isNaN && !bar.low.isNaN && bar.volume > 0

  def volumeCapQty(requested: Int, bar: Bar, volumeLimit: Double, lotSize: Int): (Int, Int) =
    if volumeLimit <= 0 then (requested, 0)
    else
      val lot   = lotSize.max(1)
      val cap   = ((bar.volume * volumeLimit).toLong / lot * lot).toInt.max(0)
      val abs   = math.abs(requested)
      val fill  = math.min(abs, cap)
      val signed = if requested >= 0 then fill else -fill
      (signed, requested - signed)

  private def barFieldValue(bar: Bar, field: BarField): Double =
    field match
      case BarField.Open   => bar.open
      case BarField.High   => bar.high
      case BarField.Low    => bar.low
      case BarField.Close  => bar.close
      case BarField.Volume => bar.volume.toDouble
