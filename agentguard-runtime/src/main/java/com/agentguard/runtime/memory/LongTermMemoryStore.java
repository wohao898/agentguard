package com.agentguard.runtime.memory;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 用户级长期记忆（pgvector 存储）。
 * 每个用户隔离（WHERE user_id = ?），召回按 embedding 余弦距离，去重阈值 0.08。
 */
@Repository
public class LongTermMemoryStore {

    private static final double DEDUP_DISTANCE = 0.08;

    private final JdbcClient jdbc;
    private final EmbeddingModel embeddingModel;

    public LongTermMemoryStore(JdbcClient jdbc, EmbeddingModel embeddingModel) {
        this.jdbc = jdbc;
        this.embeddingModel = embeddingModel;
    }

    public List<String> recall(long userId, String query, int topK) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String vector = vectorLiteral(embeddingModel.embed(query));
        return jdbc.sql("""
                        SELECT content FROM user_memory
                        WHERE user_id = :uid
                        ORDER BY embedding <=> CAST(:vec AS vector)
                        LIMIT :k
                        """)
                .param("uid", userId)
                .param("vec", vector)
                .param("k", topK)
                .query(String.class)
                .list();
    }

    public void remember(long userId, String content, String conversationId) {
        if (content == null || content.isBlank()) {
            return;
        }
        String vector = vectorLiteral(embeddingModel.embed(content));
        // 近邻去重：语义几乎相同的内容不重复入库
        Double distance = jdbc.sql("""
                        SELECT MIN(embedding <=> CAST(:vec AS vector)) FROM user_memory WHERE user_id = :uid
                        """)
                .param("uid", userId)
                .param("vec", vector)
                .query(Double.class)
                .optional().orElse(1.0);
        if (distance != null && distance < DEDUP_DISTANCE) {
            return;
        }
        jdbc.sql("""
                        INSERT INTO user_memory (user_id, content, embedding, conversation_id, created_at)
                        VALUES (:uid, :content, CAST(:vec AS vector), :cid, now())
                        """)
                .param("uid", userId)
                .param("content", content)
                .param("vec", vector)
                .param("cid", conversationId)
                .update();
    }

    public void forget(long userId) {
        jdbc.sql("DELETE FROM user_memory WHERE user_id = :uid").param("uid", userId).update();
    }

    private static String vectorLiteral(float[] embedding) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(embedding[i]);
        }
        return builder.append(']').toString();
    }
}
