package com.agentguard.knowledge;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * 重排客户端（SiliconFlow / Jina 兼容 /rerank 协议）。失败时上层降级为 RRF 顺序。
 */
@Component
public class RerankClient {

    private final RestClient client;
    private final boolean enabled;
    private final String model;

    public RerankClient(@Value("${spring.ai.openai.base-url}") String baseUrl,
                        @Value("${spring.ai.openai.api-key}") String apiKey,
                        @Value("${knowledge.rag.rerank.enabled:true}") boolean enabled,
                        @Value("${knowledge.rag.rerank.model:BAAI/bge-reranker-v2-m3}") String model) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        this.enabled = enabled && apiKey != null && !apiKey.isBlank();
        this.model = model;
    }

    public boolean enabled() {
        return enabled;
    }

    /** @return 按相关性重排后的 Chunk 列表（score 覆写为相关性分数）。 */
    @SuppressWarnings("unchecked")
    public List<HybridRetriever.Chunk> rerank(String query, List<HybridRetriever.Chunk> candidates) {
        Map<String, Object> response = client.post()
                .uri("/rerank")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "model", model,
                        "query", query,
                        "documents", candidates.stream().map(HybridRetriever.Chunk::text).toList(),
                        "top_n", candidates.size()))
                .retrieve()
                .body(Map.class);
        List<Map<String, Object>> results = (List<Map<String, Object>>) response.get("results");
        return results.stream()
                .map(item -> {
                    int index = ((Number) item.get("index")).intValue();
                    double score = item.get("relevance_score") instanceof Number n ? n.doubleValue() : 0;
                    HybridRetriever.Chunk chunk = candidates.get(index);
                    return new HybridRetriever.Chunk(chunk.source(), chunk.category(), chunk.title(),
                            chunk.text(), score);
                })
                .toList();
    }
}
