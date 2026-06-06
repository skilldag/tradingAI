package crquant.sdk

import crquant.workshop.EngineRegistry
import java.nio.charset.StandardCharsets

/** SDK API 文档 — 供 Agent / UI（M/D/T Facade） */
object SdkRegistry:

  def capabilitiesJson: String =
    val extra =
      """"sdkLifecycle":["prepare","initialize","beforeTrading","handleBar","afterTrading","handleTick"],"namespaces":["D","M","T"],"barFields":["Open","High","Low","Close","Volume"],"frequencies":["Daily","Minute"],"scriptExt":".sc""""
    s"""{${EngineRegistry.capabilitiesJson.drop(1).dropRight(1)},$extra}"""

  def apiDocJson: String =
    val ex      = StrategySourceStoreLike.exampleSc.getOrElse("")
    val starter = StrategySourceStoreLike.starterSc.getOrElse("")
    s"""{
      |"namespaces":["D","M","T"],
      |"D":{"runtime":["instruments(ctx)","tradingDay","tradingDayIndex","isRebalanceDay","prevTradingDay","nextTradingDay","current","history","currentTime","canTrade","currentDt"],
      |     "bulk":["tradingDays","instruments","historyData","features","factorValues"],
      |     "featureSyntax":"{open|high|low|close|volume}_{0..120}",
      |     "factorSyntax":"factorValues(factorId,lookback) momentum|return"},
      |"M":{"runtime":["rank","rankExpr","loadWeights","weightsOn","cash","totalValue","position","portfolio"],
      |     "bulk":["generalFeatureExtractor","derivedFeatureExtractor","filter","join","rankCrossSection","transform","shift","userFeatureExtractor","cached","cachedGeneralFeatureExtractor","cachedDerivedFeatureExtractor"],
      |     "trade":["rebalanceEqualWeight","rebalanceToWeights","order","orderTarget","orderTargetPercent","orderTargetValue","orderValue","orderPercent","orderLots","cancelOrder","openOrders","orders","trades","order"],
      |     "run":["backtest","livePaper"]},
      |"T":{"methods":["log","factorsJson","bigquantMapJson","plot","plotEquity","PlotInput","record","setOption","option","setCommission","scheduleFunction","DateRules","stockRankerDefaultRules"],
      |     "plotInputs":["PlotInput.PanelFp","PlotInput.PanelHp","PlotInput.SeriesMap","PlotInput.RawHighcharts"]},
      |"lifecycle":["prepare","initialize","beforeTrading","handleBar","afterTrading","handleOrder","handleTrade","handleTick"],
      |"ctxFields":["params.pool","params.topK","params.lookback","params.rebalance","config.commission","config.slippageBps","config.tickImmediate","config.volumeLimit","config.orderPriceFieldBuy","config.orderPriceFieldSell","config.autoCancelNonTradable","options","userStore","runMode","startDate","endDate","instruments"],
      |"runModes":["Backtest","Live"],
      |"factors":[{"id":"momentum","factorId":"FactorId.Momentum"},{"id":"return","factorId":"FactorId.Return"}],
      |"rankExpr":["momentum","return"],
      |"scriptExt":".sc",
      |"pattern":"import crquant.sdk._ ; object Strategy extends StrategyLifecycle",
      |"bigquantMap":${T.bigquantMapJson},
      |"example":${jsonStr(ex)},
      |"starter":${jsonStr(starter)}
      |}""".stripMargin

  private def jsonStr(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

/** 避免 SdkRegistry 依赖 script 包 */
private object StrategySourceStoreLike:
  def exampleSc: Option[String] = resourceText("/strategies/momentum_top10.sc")

  def starterSc: Option[String] = resourceText("/strategies/_starter.sc")

  private def resourceText(path: String): Option[String] =
    Option(getClass.getResourceAsStream(path)).map { stream =>
      try new String(stream.readAllBytes(), StandardCharsets.UTF_8)
      finally stream.close()
    }
