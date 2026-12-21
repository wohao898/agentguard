package com.agentguard.knowledge;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 知识检索 MCP 工具：供业务 Agent 与其它基座应用远程挂载使用。 */
@Component
public class KnowledgeMcpTools {

    private final HybridRetriever retriever;

    public KnowledgeMcpTools(HybridRetriever retriever) {
        this.retriever = retriever;
    }

    @Tool(name = "knowledge_search", description = "在平台知识库中检索资料（向量+关键词混合检索，返回带来源编号的片段）")
    public String knowledgeSearch(@ToolParam(description = "检索问题") String query,
                                  @ToolParam(description = "返回条数，默认 5") Integer topK) {
        int limit = topK == null || topK <= 0 ? 5 : Math.min(topK, 10);
        List<HybridRetriever.Chunk> chunks = retriever.search(query, limit);
        StringBuilder json = new StringBuilder("{\"chunks\":[");
        for (int i = 0; i < chunks.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            HybridRetriever.Chunk chunk = chunks.get(i);
            json.append("{\"index\":").append(i + 1)
                    .append(",\"source\":\"").append(escape(chunk.source()))
                    .append("\",\"title\":\"").append(escape(chunk.title()))
                    .append("\",\"score\":").append(String.format("%.4f", chunk.score()))
                    .append(",\"text\":\"").append(escape(chunk.text())).append("\"}");
        }
        return json.append("]}").toString();
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "").replace("\t", " ");
    }
}
