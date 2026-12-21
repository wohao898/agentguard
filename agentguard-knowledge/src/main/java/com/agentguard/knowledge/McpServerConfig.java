package com.agentguard.knowledge;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 把 @Tool 方法注册为 MCP Server 工具。 */
@Configuration
public class McpServerConfig {

    @Bean
    public ToolCallbackProvider knowledgeToolsProvider(KnowledgeMcpTools knowledgeMcpTools) {
        return MethodToolCallbackProvider.builder().toolObjects(knowledgeMcpTools).build();
    }
}
