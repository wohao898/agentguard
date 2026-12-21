package com.agentguard.runtime.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.Map;

/**
 * 把一个 MCP 同步客户端上的单个工具包装为 Spring AI {@link ToolCallback}。
 * 身份与参数治理由治理拦截器在调用前完成（见 agentguard-governance-starter），
 * 本适配器只负责协议转换：Spring AI tool-input(JSON) → MCP CallToolRequest → 结果文本。
 */
class McpToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(McpToolCallback.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final McpSyncClient client;
    private final McpSchema.Tool tool;

    McpToolCallback(McpSyncClient client, McpSchema.Tool tool) {
        this.client = client;
        this.tool = tool;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
                .name(tool.name())
                .description(tool.description() == null ? "" : tool.description())
                .inputSchema(schemaAsString())
                .build();
    }

    @Override
    public String call(String toolInput) {
        try {
            Map<String, Object> args = toolInput == null || toolInput.isBlank()
                    ? Map.of()
                    : MAPPER.readValue(toolInput, MAPPER.getTypeFactory().constructMapType(Map.class, String.class, Object.class));
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool.name(), args));
            return textOf(result);
        } catch (Exception e) {
            log.warn("MCP 工具调用失败 tool={} err={}", tool.name(), e.getMessage());
            return "工具调用失败：" + e.getMessage();
        }
    }

    private static String textOf(McpSchema.CallToolResult result) {
        if (result == null || result.content() == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (Object content : result.content()) {
            if (content instanceof McpSchema.TextContent textContent) {
                text.append(textContent.text()).append('\n');
            }
        }
        return text.toString().strip();
    }

    private String schemaAsString() {
        Object schema = tool.inputSchema();
        if (schema instanceof String text) {
            return text;
        }
        try {
            return schema == null ? "{}" : MAPPER.writeValueAsString(schema);
        } catch (Exception e) {
            return "{}";
        }
    }

    String toolName() {
        return tool.name();
    }

    static List<ToolCallback> of(McpSyncClient client, List<McpSchema.Tool> tools) {
        return tools.stream().map(t -> (ToolCallback) new McpToolCallback(client, t)).toList();
    }
}
