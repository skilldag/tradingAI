package examples

import crquant.ui.LocalUiServer

/** 启动本地 Web 控制台：`mill crquant.runMain examples.CrquantUi` */
object CrquantUi:
  def main(args: Array[String]): Unit =
    val port = args.headOption.flatMap(_.toIntOption).getOrElse(LocalUiServer.DefaultPort)
    LocalUiServer.start(port)
