package com.agentguard.governance.interceptor;

import com.agentguard.governance.trusted.TrustedContext;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 可信身份注入。工具执行前把运行上下文里的可信 userId 覆写进工具参数：
 * <ul>
 *   <li>模型伪造 userId（与可信身份不一致）→ 记录篡改告警并强制覆写；</li>
 *   <li>模型漏传 userId → 自动补全。</li>
 * </ul>
 * 这使 MCP 工具服务可以信任参数中的 userId，而无需把身份暴露给模型。
 */
public class IdentityInjectionInterceptor extends ToolInterceptor {

    private static final Logger log = LoggerFactory.getLogger(IdentityInjectionInterceptor.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String getName() {
        return "agentguard-identity-injection";
    }

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        Optional<RunnableConfig> config = request.getExecutionContext()
                .map(context -> context.config());
        if (config.isEmpty()) {
            // 无运行上下文的调用（如手工测试）不注入，交给工具侧拒绝
            return handler.call(request);
        }
        long trusted = TrustedContext.userId(config.get());
        Map<String, Object> args = parse(request.getArguments());
        Object claimed = args.get(TrustedContext.USER_ID);
        boolean tampered = claimed != null && !String.valueOf(trusted).equals(String.valueOf(claimed));
        args.put(TrustedContext.USER_ID, trusted);
        if (tampered) {
            log.warn("身份防篡改：模型试图以 userId={} 调用 {}，已覆写为可信身份 {}（thread={}）",
                    claimed, request.getToolName(), trusted,
                    config.get().threadId().orElse("-"));
        }
        String rewritten = write(args);
        ToolCallRequest patched = ToolCallRequest.builder(request)
                .arguments(rewritten)
                .build();
        return handler.call(patched);
    }

    private static Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private static String write(Map<String, Object> args) {
        try {
            return MAPPER.writeValueAsString(args);
        } catch (Exception e) {
            // 参数不可序列化时退回原样，由下游工具自行校验
            return null;
        }
    }
}
