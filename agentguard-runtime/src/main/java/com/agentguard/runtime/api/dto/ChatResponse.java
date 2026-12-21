package com.agentguard.runtime.api.dto;

import java.util.List;

/**
 * 对话响应。status = ANSWERED（已回答）或 PENDING_APPROVAL（写操作等待人工审批）。
 */
public record ChatResponse(String conversationId, String answer, Status status,
                           List<PendingApproval> pendingApprovals, String guardStatus) {

    public enum Status { ANSWERED, PENDING_APPROVAL }

    public record PendingApproval(String interruptionId, String callId, String toolName,
                                  String arguments, String description) {
    }

    public static ChatResponse answered(String conversationId, String answer, String guardStatus) {
        return new ChatResponse(conversationId, answer, Status.ANSWERED, null, guardStatus);
    }

    public static ChatResponse pending(String conversationId, List<PendingApproval> approvals) {
        return new ChatResponse(conversationId, null, Status.PENDING_APPROVAL, approvals, null);
    }
}
