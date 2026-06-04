# Tasks: feat-agent-chat-stream

## T1: JdkSseStreamWriter + 集成测
- [x] JdkSseStreamWriter.scala
- [x] JdkSseStreamWriterIntegration.scala

## T2: Agent chatStream + config
- [x] CrquantAgentConfig.forStreaming
- [x] QuantShellAgent.chatStream；JSON chat 去掉 pending 拼正文

## T3: HTTP handler + 路由
- [x] AgentChatStreamHandler.scala
- [x] LocalUiServer 注册 /api/agent/chat/stream

## T4: UI + session JSON
- [x] index.html sendChatStream
- [x] AgentSessionJson reasoning/toolCalls

## T5: 文档
- [x] todo.md、CR-AGENT-INTEGRATION-zh.md
