package cragent.graph

import cragent.config.EnvLoader

object ReplanConfig:
  def maxCount: Int =
    EnvLoader.load().getOrElse("CR_AGENT_MAX_REPLAN", "2").toInt
