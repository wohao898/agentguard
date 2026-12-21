package com.agentguard.runtime.conversation;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class ConversationRepository {

    public record Conversation(String id, long userId, String title) {
    }

    private final JdbcClient jdbc;

    public ConversationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 解析或创建会话；非本人会话返回 empty。 */
    public Conversation resolveOrCreate(String conversationId, long userId, String firstMessage) {
        if (conversationId == null || conversationId.isBlank()) {
            Conversation conversation = new Conversation(UUID.randomUUID().toString(), userId, firstTitle(firstMessage));
            jdbc.sql("INSERT INTO conversations (id, user_id, title, created_at, updated_at) VALUES (:id, :uid, :title, now(), now())")
                    .param("id", conversation.id()).param("uid", userId).param("title", conversation.title())
                    .update();
            return conversation;
        }
        return findOwned(conversationId, userId).orElseGet(() -> {
            jdbc.sql("INSERT INTO conversations (id, user_id, title, created_at, updated_at) VALUES (:id, :uid, :title, now(), now())")
                    .param("id", conversationId).param("uid", userId).param("title", firstTitle(firstMessage))
                    .update();
            return new Conversation(conversationId, userId, firstTitle(firstMessage));
        });
    }

    public Optional<Conversation> findOwned(String conversationId, long userId) {
        try {
            return jdbc.sql("SELECT id, user_id, title FROM conversations WHERE id = :id AND user_id = :uid")
                    .param("id", conversationId).param("uid", userId)
                    .query((rs, rowNum) -> new Conversation(rs.getString("id"), rs.getLong("user_id"), rs.getString("title")))
                    .optional();
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public void touch(String conversationId) {
        jdbc.sql("UPDATE conversations SET updated_at = now() WHERE id = :id").param("id", conversationId).update();
    }

    private static String firstTitle(String message) {
        if (message == null || message.isBlank()) {
            return "新会话";
        }
        return message.length() > 30 ? message.substring(0, 30) + "…" : message;
    }
}
