package cragent.stream

import cragent.message.*

trait StreamWriter:
  def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit
  def writeThinkingDelta(delta: String, toolRound: Int): Unit
  def writeContentDelta(delta: String): Unit
  def writeToolCall(toolCalls: List[ToolCall]): Unit
  def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit
  def completePlan(content: String): Unit
  def error(message: String): Unit

object StreamWriter:
  object NoOp extends StreamWriter:
    def writeThinking(content: String, toolRound: Int, replace: Boolean = true): Unit = ()
    def writeThinkingDelta(delta: String, toolRound: Int): Unit = ()
    def writeContentDelta(delta: String): Unit = ()
    def writeToolCall(toolCalls: List[ToolCall]): Unit = ()
    def complete(content: String, thinking: String, usage: Option[TokenUsage]): Unit = ()
    def completePlan(content: String): Unit = ()
    def error(message: String): Unit = ()
