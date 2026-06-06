package crquant.sdk

import dotty.tools.dotc.Main
import java.net.URLClassLoader
import java.nio.file.{Files, Path}

/** 加载 .sc 策略 — dotty 编译 + ClassLoader（对标 Ammonite 宿主） */
object ScalaScriptSession:

  private val LifecycleNames =
    Set("prepare", "initialize", "beforeTrading", "handleBar", "afterTrading", "handleTick")

  def validate(source: String): Either[String, Unit] =
    load(source).map(_ => ())

  def load(source: String): Either[String, StrategyLifecycle] =
    val dir = Files.createTempDirectory("crq-sc-")
    val out = dir.resolve("out")
    val src = dir.resolve("Strategy.scala")
    try
      Files.createDirectories(out)
      Files.writeString(src, fileSource(source))
      val cp   = System.getProperty("java.class.path")
      val args = Array(
        src.toAbsolutePath.toString,
        "-d",
        out.toAbsolutePath.toString,
        "-classpath",
        cp,
      )
      val reporter = Main.process(args)
      if reporter.hasErrors then Left(formatErrors(reporter))
      else loadModule(out)
    catch case e: Exception => Left(Option(e.getMessage).getOrElse(e.toString))

  private def formatErrors(reporter: dotty.tools.dotc.reporting.Reporter): String =
    var rest = reporter.allErrors
    val buf  = new StringBuilder
    while rest.nonEmpty do
      buf.append(rest.head.toString)
      rest = rest.tail
      if rest.nonEmpty then buf.append("; ")
    if buf.isEmpty then "Scala 编译失败" else buf.toString

  private def loadModule(out: Path): Either[String, StrategyLifecycle] =
    try
      val cl  = URLClassLoader(Array(out.toUri.toURL), classOf[StrategyLifecycle].getClassLoader)
      val cls = Class.forName("Strategy$", true, cl)
      cls.getField("MODULE$").get(null) match
        case lc: StrategyLifecycle => Right(lc)
        case other                 => Left(s"Strategy 须 extends StrategyLifecycle，实际: ${other.getClass.getName}")
    catch case e: Exception => Left(Option(e.getMessage).getOrElse(e.toString))

  private def fileSource(source: String): String =
    val trimmed = source.trim
    if trimmed.contains("extends StrategyLifecycle") then trimmed
    else wrapTopLevel(trimmed)

  private def wrapTopLevel(source: String): String =
    val lines = source.linesIterator.toVector.filterNot(_.trim.startsWith("import crquant.sdk"))
    val body = lines.map { line =>
      val t = line.trim
      if t.startsWith("def ") then
        val name = t.stripPrefix("def ").takeWhile(c => c != '(' && c != ':')
        val inner =
          if LifecycleNames.contains(name) then line.replaceFirst("def ", "override def ")
          else line
        "  " + inner
      else if t.isEmpty then line
      else "  " + line
    }.mkString("\n")
    s"""import crquant.sdk._
       |
       |object Strategy extends StrategyLifecycle:
       |$body
       |""".stripMargin
