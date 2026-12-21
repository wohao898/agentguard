package com.agentguard.knowledge;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 混合检索器（改编自团队导购项目的 HybridRetriever）：
 * 向量腿（pgvector）+ 关键词腿（中文二元组 ILIKE 打分）→ RRF(k=60) 融合 → 可选重排。
 */
@Service
public class HybridRetriever {

    public record Chunk(String source, String category, String title, String text, double score) {
    }

    private static final int RRF_K = 60;

    private final VectorStore vectorStore;
    private final JdbcClient jdbc;
    private final RerankClient rerankClient;
    private final int vectorTopK;
    private final int keywordTopK;

    public HybridRetriever(VectorStore vectorStore, JdbcClient jdbc, RerankClient rerankClient,
                           @Value("${knowledge.rag.vector-top-k:20}") int vectorTopK,
                           @Value("${knowledge.rag.keyword-top-k:20}") int keywordTopK) {
        this.vectorStore = vectorStore;
        this.jdbc = jdbc;
        this.rerankClient = rerankClient;
        this.vectorTopK = vectorTopK;
        this.keywordTopK = keywordTopK;
    }

    public List<Chunk> search(String query, int finalTopK) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        List<Map.Entry<String, Double>> fused = rrfFuse(vectorHits(query), keywordHits(query));
        List<Chunk> candidates = fused.stream().limit(finalTopK * 2)
                .map(hit -> load(hit.getKey(), hit.getValue()))
                .filter(chunk -> chunk != null)
                .toList();
        if (!rerankClient.enabled() || candidates.size() < 2) {
            return candidates.stream().limit(finalTopK).toList();
        }
        try {
            return rerankClient.rerank(query, candidates).stream().limit(finalTopK).toList();
        } catch (Exception e) {
            return candidates.stream().limit(finalTopK).toList();
        }
    }

    /** 向量腿：返回 docId → 倒数排名。 */
    private Map<String, Double> vectorHits(String query) {
        Map<String, Double> ranks = new LinkedHashMap<>();
        try {
            List<Document> docs = vectorStore.similaritySearch(
                    SearchRequest.builder().query(query).topK(vectorTopK).build());
            int rank = 1;
            for (Document doc : docs) {
                ranks.putIfAbsent(String.valueOf(doc.getId()), 1.0 / (RRF_K + rank++));
            }
        } catch (Exception ignored) {
            // 向量腿失败时仍可用关键词腿
        }
        return ranks;
    }

    /** 关键词腿：中文二元组 ILIKE 命中计数排名。 */
    private Map<String, Double> keywordHits(String query) {
        Map<String, Double> ranks = new LinkedHashMap<>();
        List<String> terms = terms(query);
        if (terms.isEmpty()) {
            return ranks;
        }
        StringBuilder condition = new StringBuilder();
        for (int i = 0; i < terms.size(); i++) {
            if (i > 0) {
                condition.append(" OR ");
            }
            condition.append("content LIKE :t").append(i);
        }
        var params = new HashMap<String, Object>();
        for (int i = 0; i < terms.size(); i++) {
            params.put("t" + i, "%" + terms.get(i) + "%");
        }
        try {
            var candidates = jdbc
                    .sql("SELECT id::text AS doc_id, content FROM vector_store WHERE (" + condition + ") LIMIT "
                            + keywordTopK * 4)
                    .params(params)
                    .query((rs, n) -> Map.entry(rs.getString("doc_id"), rs.getString("content")))
                    .list();
            // 命中词计数打分（Java 侧，避免方言复杂 SQL）
            List<Map.Entry<String, Integer>> scored = candidates.stream()
                    .map(entry -> Map.entry(entry.getKey(), countHits(entry.getValue(), terms)))
                    .filter(entry -> entry.getValue() > 0)
                    .sorted((x, y) -> Integer.compare(y.getValue(), x.getValue()))
                    .limit(keywordTopK)
                    .toList();
            int rank = 1;
            for (var hit : scored) {
                ranks.merge(hit.getKey(), 1.0 / (RRF_K + rank++), Double::sum);
            }
        } catch (Exception ignored) {
            // 关键词腿失败不影响向量腿
        }
        return ranks;
    }

    private static int countHits(String content, List<String> terms) {
        int count = 0;
        for (String term : terms) {
            int index = content.indexOf(term);
            while (index >= 0) {
                count++;
                index = content.indexOf(term, index + term.length());
            }
        }
        return count;
    }

    /** RRF 融合两路排名，返回 docId → 融合分（降序）。 */
    private static List<Map.Entry<String, Double>> rrfFuse(Map<String, Double> a, Map<String, Double> b) {
        Map<String, Double> score = new LinkedHashMap<>();
        a.forEach((id, s) -> score.merge(id, s, Double::sum));
        b.forEach((id, s) -> score.merge(id, s, Double::sum));
        return score.entrySet().stream()
                .sorted((x, y) -> Double.compare(y.getValue(), x.getValue()))
                .toList();
    }

    private Chunk load(String docId, double score) {
        try {
            return jdbc.sql("SELECT content, metadata FROM vector_store WHERE id = CAST(:id AS uuid)")
                    .param("id", docId)
                    .query((rs, n) -> {
                        String metadata = rs.getString("metadata");
                        return new Chunk(
                                meta(metadata, "source", "未知来源"),
                                meta(metadata, "category", ""),
                                meta(metadata, "title", ""),
                                rs.getString("content"),
                                score);
                    })
                    .optional().orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    private static String meta(String metadataJson, String key, String fallback) {
        try {
            var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(metadataJson);
            if (node.has(key) && !node.get(key).isNull()) {
                return node.get(key).asText();
            }
        } catch (Exception ignored) {
            // 元数据解析失败退回默认值
        }
        return fallback;
    }

    /** 中文二元组分词（不依赖分词器，短查询实用）。 */
    static List<String> terms(String query) {
        String cleaned = query.replaceAll("\\s+", "");
        List<String> terms = new ArrayList<>();
        for (int i = 0; i + 2 <= cleaned.length(); i += 2) {
            terms.add(cleaned.substring(i, i + 2));
        }
        return terms;
    }
}
