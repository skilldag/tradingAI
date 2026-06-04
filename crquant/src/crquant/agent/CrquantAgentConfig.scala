package crquant.agent

import cragent.config.{AgentConfig, EnvLoader}

/** UI / Plan 用 Agent 配置：读取 .env 中 CR_AGENT_*（含 API URL、模型）。 */
object CrquantAgentConfig:

  def load(stream: Boolean = false, defaultMaxSteps: Int = 15): AgentConfig =
    val env = EnvLoader.load()
    AgentConfig(
      apiKey = env.getOrElse("CR_AGENT_API_KEY", ""),
      apiBaseUrl = env.getOrElse("CR_AGENT_API_URL", "https://api.openai.com/v1"),
      model = env.getOrElse("CR_AGENT_MODEL", "gpt-4o"),
      maxThinkingSteps = env.get("CR_AGENT_MAX_STEPS").fold(defaultMaxSteps)(_.toInt),
      timeoutSeconds = env.getOrElse("CR_AGENT_TIMEOUT", "300").toDouble,
      stream = stream,
      compactEnabled = env.getOrElse("CR_AGENT_COMPACT_ENABLED", "true").toBoolean,
      sessionCompactAfter = env.getOrElse("CR_AGENT_SESSION_COMPACT_AFTER", "12").toInt,
    )
