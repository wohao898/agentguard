package com.agentguard.runtime.api.dto;

import java.util.List;

/** 审批决策请求：决策 APPROVE / REJECT / EDIT（EDIT 需提供修改后的 arguments）。 */
public record ApprovalDecisionRequest(String conversationId, List<Decision> decisions) {

    public record Decision(String callId, String decision, String arguments, String reason) {
    }
}
