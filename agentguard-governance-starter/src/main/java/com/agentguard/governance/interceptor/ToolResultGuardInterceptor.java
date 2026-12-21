package com.agentguard.governance.interceptor;

import com.agentguard.governance.guard.EvidenceInjectionGuard;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 工具结果防注入：工具/知识库返回内容在进入模型上下文前清洗指令性内容，
 * 把“数据是数据、指令是指令”这条防线从单个项目泛化为平台能力。
 */
public class ToolResultGuardInterceptor extends ToolInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ToolResultGuardInterceptor.class);

    private final EvidenceInjectionGuard guard;

    public ToolResultGuardInterceptor(EvidenceInjectionGuard guard) {
        this.guard = guard;
    }

    @Override
    public String getName() {
        return "agentguard-tool-result-guard";
    }

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        ToolCallResponse response = handler.call(request);
        if (response.isError() || response.getResult() == null) {
            return response;
        }
        String cleaned = guard.sanitize(response.getResult());
        if (cleaned.length() != response.getResult().length()) {
            log.warn("工具结果清洗：tool={} 的返回中剔除了疑似提示注入内容", request.getToolName());
        }
        return ToolCallResponse.success(request.getToolCallId(), request.getToolName(), cleaned);
    }
}
