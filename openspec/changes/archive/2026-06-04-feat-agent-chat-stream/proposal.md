# Proposal: Agent Chat SSE Stream

## Why

Dock 对话阻塞 300s 才返回整段回复，无 reasoning / tool 进度 / token 流，体验差。

## What

- `POST /api/agent/chat/stream`（JDK SSE + `JdkSseStreamWriter`）
- UI `fetch` 流解析；保留 JSON `/api/agent/chat` 供集成测
- Plan Tab 不改

## Spec

`docs/superpowers/specs/2026-06-04-agent-chat-stream-design.md`
