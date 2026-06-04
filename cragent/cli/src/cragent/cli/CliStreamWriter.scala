package cragent.cli

import cragent.message.*
import cragent.stream.StreamWriter

final class CliStreamWriter extends StreamWriter:
  private val Gray = "\u001b[90m"
  private val Yellow = "\u001b[33m"
  private val Red = "\u001b[31m"
  private val Reset = "\u001b[0m"
  private var thinkingActive = false

  def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit =
    closeThinkingLine()
    print(s"$Gray[思考] $content$Reset")
    System.out.flush()
    thinkingActive = true

  def writeThinkingDelta(delta: String, toolRound: Int): Unit =
    if !thinkingActive then
      print(s"$Gray[思考] $Reset")
      thinkingActive = true
    print(delta)
    System.out.flush()

  def writeContentDelta(delta: String): Unit =
    closeThinkingLine()
    print(delta)
    System.out.flush()

  def writeToolCall(toolCalls: List[ToolCall]): Unit =
    closeThinkingLine()
    toolCalls.foreach(tc => println(s"$Yellow[工具] ${tc.name}$Reset"))

  def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit =
    closeThinkingLine()
    println()

  def completePlan(content: String): Unit = complete(content, "", None)

  def error(message: String): Unit =
    closeThinkingLine()
    println(s"$Red error: $message$Reset")

  private def closeThinkingLine(): Unit =
    if thinkingActive then
      println()
      thinkingActive = false
