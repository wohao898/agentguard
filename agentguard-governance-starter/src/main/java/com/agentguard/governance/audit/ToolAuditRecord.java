package com.agentguard.governance.audit;

import java.util.Map;

/** 一次工具调用的审计记录（Spring 应用事件 + 落库两种去向）。 */
public record ToolAuditRecord(
        Long userId,
        String conversationId,
        String toolName,
        String toolCallId,
        String arguments,
        String result,
        boolean success,
        boolean denied,
        String error,
        long durationMs,
        long occurredAt) {

    public Map<String, Object> toMap() {
        return Map.of(
                "userId", userId == null ? -1 : userId,
                "conversationId", conversationId == null ? "" : conversationId,
                "toolName", toolName == null ? "" : toolName,
                "toolCallId", toolCallId == null ? "" : toolCallId,
                "arguments", arguments == null ? "" : arguments,
                "success", success,
                "denied", denied,
                "error", error == null ? "" : error,
                "durationMs", durationMs,
                "occurredAt", occurredAt);
    }
}
