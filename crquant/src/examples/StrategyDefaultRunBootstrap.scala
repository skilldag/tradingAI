package examples

import crquant.workshop.{RunOverrides, StrategyCatalog, StrategyRunner}
import java.nio.file.Paths

/** 为内置策略生成默认参数回测 run（需本地 qlib 数据） */
@main def strategyDefaultRunBootstrap(): Unit =
  val root = Paths.get(sys.props.getOrElse("user.dir", "."))
  StrategyCatalog.entries.foreach { entry =>
    StrategyRunner.runBacktest(root, entry, RunOverrides(), entry.id, isDefault = true) match
      case Left(msg)  => println(s"${entry.id}: SKIP — $msg")
      case Right(out) => println(s"${entry.id}: default run ${out.run.id}\n${out.summary}")
  }
