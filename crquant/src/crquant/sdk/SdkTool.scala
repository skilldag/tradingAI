package crquant.sdk

import crquant.research.RecordArtifact
import crquant.workshop.EngineRegistry
import java.nio.file.Path
import java.time.LocalDate

/** T/工具 — 无状态 Facade */
object T:
  def log(ctx: StrategyContext, msg: String): Unit =
    ctx.log(msg)

  def factorsJson: String =
    EngineRegistry.capabilitiesJson

  def plot(ctx: StrategyContext, df: PlotInput, params: PlotParams): Either[String, Path] =
    PlotConverter.toHighcharts(df, params).flatMap { hc =>
      val plotTitle = params.title.getOrElse(
        hc.hcursor.downField("title").downField("text").as[String].toOption.getOrElse("plot"),
      )
      withPlotConfig(ctx) { (root, sid) =>
        PlotArtifact.writeHighcharts(root, sid, plotTitle, hc).map { path =>
          ctx.log(s"plot written: $path")
          path
        }
      }
    }

  def plot(
      ctx: StrategyContext,
      title: String,
      dates: Seq[LocalDate],
      values: Seq[Double],
      series: String = "series",
  ): Either[String, Path] =
    withPlotConfig(ctx) { (root, sid) =>
      PlotArtifact.write(root, sid, title, dates, values, series).map { path =>
        ctx.log(s"plot written: $path")
        path
      }
    }

  def plotEquity(ctx: StrategyContext, dates: Seq[LocalDate], equity: Seq[Double]): Either[String, Path] =
    plot(ctx, title = "equity", dates = dates, values = equity, series = "equity")

  private def withPlotConfig(
      ctx: StrategyContext,
  )(f: (Path, String) => Either[String, Path]): Either[String, Path] =
    ctx match
      case c: PortfolioStrategyContext =>
        c.plotConfig match
          case None => Left("plot: dataRoot not configured")
          case Some((root, sid)) => f(root, sid)
      case _ => Left("plot: StrategyContext has no dataRoot")

  def stockRankerDefaultRules: Seq[ColumnTransformRule] =
    Seq(ColumnTransformRule.Regex("^close_\\d+$", TransformOp.Scale(100)))

  def setOption(ctx: StrategyContext, key: String, value: Any): Unit =
    ctx.options.update(key, value)

  def option(ctx: StrategyContext, key: String): Option[Any] =
    ctx.options.get(key)

  def setCommission(
      ctx: StrategyContext,
      buyCost: Double,
      sellCost: Double,
      minCost: Double = 5.0,
  ): Unit =
    ctx.config.commission = ctx.config.commission.copy(
      commissionRate = buyCost,
      sellCommissionRate = Some(sellCost),
      minCommission = minCost,
    )

  def scheduleFunction(
      ctx: StrategyContext,
      dateRule: ScheduleDateRule,
  )(fn: (StrategyContext, BarData) => Unit): Unit =
    ctx match
      case c: PortfolioStrategyContext => c.addSchedule(dateRule, fn)
      case _                             => ctx.log("scheduleFunction: unsupported context")

  object DateRules:
    def everyDay: ScheduleDateRule                       = ScheduleDateRule.EveryDay
    def weekStart(offset: Int = 0): ScheduleDateRule     = ScheduleDateRule.WeekStart(offset)
    def weekEnd(offset: Int = 0): ScheduleDateRule       = ScheduleDateRule.WeekEnd(offset)
    def monthStart(offset: Int = 0): ScheduleDateRule     = ScheduleDateRule.MonthStart(offset)
    def monthEnd(offset: Int = 0): ScheduleDateRule       = ScheduleDateRule.MonthEnd(offset)
    def everyNDays(n: Int): ScheduleDateRule              = ScheduleDateRule.EveryNDays(n)

  def record(ctx: StrategyContext, values: Map[String, Double]): Unit =
    if values.isEmpty then return
    ctx match
      case c: PortfolioStrategyContext =>
        c.plotConfig match
          case None => ctx.log(s"record: $values")
          case Some((root, sid)) =>
            val day = try D.tradingDay(ctx)
            catch case _: Exception => java.time.LocalDate.now()
            RecordArtifact.append(root, sid, day, values) match
              case Left(err) => ctx.log(s"record failed: $err")
              case Right(p)  => ctx.log(s"record written: $p")
      case _ => ctx.log(s"record: $values")

  def record(ctx: StrategyContext, key: String, value: Double): Unit =
    record(ctx, Map(key -> value))

  def bigquantMapJson: String =
    """{
      |"D.instruments":"D.instruments(ctx) | D.instruments(start,end,market)",
      |"D.trading_days":"D.tradingDays(start,end,market)",
      |"D.history_data":"D.historyData(instruments,start,end,fields,...)",
      |"D.features":"D.features(instruments,start,end,fields close_0..)",
      |"D.factorValues":"D.factorValues(instruments,start,end,factorId,lookback)",
      |"data.current":"D.current(data,sym,field)",
      |"handle_data":"handleBar(ctx,data)",
      |"prepare":"prepare(ctx)",
      |"initialize":"initialize(ctx)",
      |"data.can_trade":"D.canTrade(data,sym)",
      |"data.current_dt":"D.currentDt(data)",
      |"context.options":"ctx.options / T.setOption / T.option",
      |"record":"T.record(ctx, key, value)",
      |"set_commission":"T.setCommission(ctx, buy, sell, min)",
      |"schedule_function":"T.scheduleFunction(ctx, T.DateRules.weekStart())(fn)",
      |"context.portfolio.cash":"M.portfolio.cash(ctx)",
      |"context.portfolio.total_value":"M.portfolio.totalValue(ctx)",
      |"context.portfolio.positions":"M.portfolio.positions(ctx)",
      |"M.general_feature_extractor":"M.generalFeatureExtractor(...)",
      |"M.derived_feature_extractor":"M.derivedFeatureExtractor(panel, exprs)",
      |"M.transform.v2":"M.transform(panel, TransformConfig(...))",
      |"M.cached":"M.cached(ns, params){...} / M.cachedGeneralFeatureExtractor(...)",
      |"M.join":"M.join(leftPanel, rightPanel)",
      |"M.filter.v3":"M.filter(panel, expr)",
      |"M.trade.v3":"M.run.backtest / StrategyLifecycle",
      |"T.plot":"T.plot(ctx, PlotInput.PanelFp(panel), title=..., y=..., candlestick=...) / plotEquity",
      |"order":"M.trade.order(ctx,...)",
      |"order_target_percent":"M.trade.orderTargetPercent(ctx,...)",
      |"order_value":"M.trade.orderValue(ctx,...)",
      |"order_lots":"M.trade.orderLots(ctx,...)",
      |"order_percent":"M.trade.orderPercent(ctx,...)",
      |"cancel_order":"M.trade.cancelOrder(ctx,...)",
      |"M.trade.v2":"M.run.backtest / StrategySdkRunner",
      |"rank":"M.rank(ctx,factorId,lookback)",
      |"T.plot.v2":"T.plot(ctx, PlotInput, title, y, candlestick, options)"
      |}""".stripMargin
