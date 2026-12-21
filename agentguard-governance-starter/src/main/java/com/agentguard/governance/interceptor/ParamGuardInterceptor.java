package com.agentguard.governance.interceptor;

import com.agentguard.governance.policy.PolicyEngine;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 参数级策略拦截器：在身份注入之后执行，对命中规则且违规的调用直接返回
 * {@code permissionDenied}，拒绝理由进入模型上下文，模型会向用户如实说明。
 */
public class ParamGuardInterceptor extends ToolInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ParamGuardInterceptor.class);

    private final PolicyEngine policyEngine;

    public ParamGuardInterceptor(PolicyEngine policyEngine) {
        this.policyEngine = policyEngine;
    }

    @Override
    public String getName() {
        return "agentguard-param-guard";
    }

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        List<String> violations = policyEngine.violations(request.getToolName(), request.getArguments());
        if (!violations.isEmpty()) {
            String reason = String.join("；", violations);
            log.warn("参数策略拒绝：tool={} args={} reason={}", request.getToolName(), request.getArguments(), reason);
            return ToolCallResponse.error(request.getToolCallId(), request.getToolName(),
                    "调用被治理策略拒绝：" + reason);
        }
        return handler.call(request);
    }
}
