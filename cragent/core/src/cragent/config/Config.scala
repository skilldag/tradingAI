package cragent.config

import java.nio.file.{Files, Paths}

object EnvLoader:
  def load(): Map[String, String] =
    val fromFile = scala.collection.mutable.Map.empty[String, String]
    val path = Paths.get(".env")
    if Files.exists(path) then
      Files.readAllLines(path).forEach { line =>
        val stripped = line.trim
        if stripped.nonEmpty && !stripped.startsWith("#") then
          val eq = stripped.indexOf('=')
          if eq > 0 then
            val key = stripped.substring(0, eq).trim
            val value = stripped.substring(eq + 1).trim
            if key.nonEmpty then fromFile.update(key, value)
      }
    sys.env.toMap ++ fromFile.toMap

final case class AgentConfig(
    maxThinkingSteps: Int = 25,
    timeoutSeconds: Double = 300.0,
    apiBaseUrl: String = "https://api.openai.com/v1",
    apiKey: String = "",
    model: String = "gpt-4o",
    staticDir: String = "web/dist",
    stream: Boolean = true,
    apiThinking: Boolean = false,
    compactEnabled: Boolean = true,
    sessionCompactAfter: Int = 12,
)

object AgentConfig:
  def fromEnv(): AgentConfig =
    val env = EnvLoader.load()
    val config = AgentConfig(
      maxThinkingSteps = env.getOrElse("CR_AGENT_MAX_STEPS", "25").toInt,
      timeoutSeconds = env.getOrElse("CR_AGENT_TIMEOUT", "300").toDouble,
      apiBaseUrl = env.getOrElse("CR_AGENT_API_URL", "https://api.openai.com/v1"),
      apiKey = env.getOrElse("CR_AGENT_API_KEY", ""),
      model = env.getOrElse("CR_AGENT_MODEL", "gpt-4o"),
      staticDir = env.getOrElse("CR_AGENT_STATIC_DIR", "web/dist"),
      stream = env.getOrElse("CR_AGENT_STREAM", "true").toBoolean,
      apiThinking = env.getOrElse("CR_AGENT_API_THINKING", "false").toBoolean,
      compactEnabled = env.getOrElse("CR_AGENT_COMPACT_ENABLED", "true").toBoolean,
      sessionCompactAfter = env.getOrElse("CR_AGENT_SESSION_COMPACT_AFTER", "12").toInt,
    )
    require(config.maxThinkingSteps > 0, "maxThinkingSteps must be > 0")
    require(config.timeoutSeconds > 0, "timeout must be > 0")
    require(config.sessionCompactAfter > 0, "sessionCompactAfter must be > 0")
    require(config.apiKey.nonEmpty, "api_key must not be empty")
    config
