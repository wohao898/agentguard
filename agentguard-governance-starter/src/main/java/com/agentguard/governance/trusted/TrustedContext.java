package com.agentguard.governance.trusted;

import com.alibaba.cloud.ai.graph.RunnableConfig;
import org.springframework.ai.chat.model.ToolContext;

/**
 * 可信运行上下文（改编自团队秒杀商城/导购项目的 RunContext，泛化为 starter 通用能力）。
 * <p>
 * 核心原则：userId 由网关校验后经 RunnableConfig metadata 注入，只存在一处可信来源；
 * 模型参数中出现的任何 userId 都被视为不可信输入，由 {@code IdentityInjectionInterceptor} 统一覆写。
 */
public final class TrustedContext {

    public static final String USER_ID = "userId";
    public static final String CONVERSATION_ID = "conversationId";

    /** agent-framework 在 ToolContext 中回传运行配置的约定 key。 */
    private static final String AGENT_CONFIG_KEY = "_AGENT_CONFIG_";

    private TrustedContext() {
    }

    public static RunnableConfig config(String conversationId, long userId) {
        return RunnableConfig.builder()
                .threadId(conversationId)
                .addMetadata(CONVERSATION_ID, conversationId)
                .addMetadata(USER_ID, userId)
                .build();
    }

    public static long userId(RunnableConfig config) {
        return config.metadata(USER_ID)
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::longValue)
                .orElseThrow(() -> new IllegalStateException("运行上下文缺少用户身份，拒绝执行"));
    }

    public static long userId(ToolContext toolContext) {
        if (toolContext.getContext().get(AGENT_CONFIG_KEY) instanceof RunnableConfig config) {
            return userId(config);
        }
        throw new IllegalStateException("工具上下文缺少 Agent 运行配置，拒绝执行工具");
    }
}
