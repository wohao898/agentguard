package com.agentguard.governance.audit;

import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallExecutionContext;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import com.agentguard.governance.trusted.TrustedContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 全链路工具审计。仅记录真实执行的调用（被权限策略拒绝或等待审批的调用没有执行，不在此处记录）；
 * 审计事件通过 Spring 事件广播，落库由宿主应用的监听器决定（本 starter 不绑定具体存储）。
 * 审计写入失败只记日志，不影响主流程。
 */
public class ToolAuditInterceptor extends ToolInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ToolAuditInterceptor.class);

    private final ApplicationEventPublisher publisher;

    public ToolAuditInterceptor(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public String getName() {
        return "agentguard-tool-audit";
    }

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        long start = System.nanoTime();
        long occurredAt = System.currentTimeMillis();
        ToolCallResponse response;
        try {
            response = handler.call(request);
        } catch (RuntimeException e) {
            publish(request, null, false, false, e.getMessage(), start, occurredAt);
            throw e;
        }
        boolean denied = Boolean.TRUE.equals(response.getMetadata()
                .get("spring.ai.alibaba.permissionDenied"));
        publish(request, response.getResult(), !response.isError(), denied, null, start, occurredAt);
        return response;
    }

    private void publish(ToolCallRequest request, String result, boolean success, boolean denied,
                         String error, long start, long occurredAt) {
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        try {
            Long userId = request.getExecutionContext()
                    .map(ToolCallExecutionContext::config)
                    .flatMap(config -> config.metadata(TrustedContext.USER_ID)
                            .filter(Number.class::isInstance)
                            .map(Number.class::cast)
                            .map(Number::longValue))
                    .orElse(null);
            String conversationId = request.getExecutionContext()
                    .map(ToolCallExecutionContext::config)
                    .flatMap(RunnableConfig::threadId)
                    .orElse(null);
            publisher.publishEvent(new ToolAuditRecord(userId, conversationId, request.getToolName(),
                    request.getToolCallId(), request.getArguments(), result, success, denied, error,
                    durationMs, occurredAt));
        } catch (RuntimeException e) {
            log.error("工具审计发布失败 tool={}", request.getToolName(), e);
        }
    }
}
