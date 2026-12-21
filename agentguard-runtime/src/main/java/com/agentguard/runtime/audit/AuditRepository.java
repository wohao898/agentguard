package com.agentguard.runtime.audit;

import com.agentguard.governance.audit.ToolAuditRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 治理事件落库：监听 starter 广播的工具审计事件，写入 PostgreSQL。 */
@Repository
public class AuditRepository {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AuditRepository.class);

    private final JdbcClient jdbc;

    public AuditRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @org.springframework.context.event.EventListener
    public void onToolAudit(ToolAuditRecord event) {
        try {
            jdbc.sql("""
                            INSERT INTO tool_call_audit
                            (user_id, conversation_id, tool_name, tool_call_id, arguments, result, success, denied, error, duration_ms, occurred_at)
                            VALUES (:uid, :cid, :tool, :callId, :args, :result, :success, :denied, :error, :duration, to_timestamp(:occurred / 1000.0))
                            """)
                    .param("uid", event.userId())
                    .param("cid", event.conversationId())
                    .param("tool", event.toolName())
                    .param("callId", event.toolCallId())
                    .param("args", truncate(event.arguments(), 2000))
                    .param("result", truncate(event.result(), 4000))
                    .param("success", event.success())
                    .param("denied", event.denied())
                    .param("error", event.error())
                    .param("duration", event.durationMs())
                    .param("occurred", event.occurredAt())
                    .update();
        } catch (RuntimeException e) {
            // 审计失败不影响主流程，仅告警
            org.slf4j.LoggerFactory.getLogger(AuditRepository.class)
                    .error("审计落库失败 tool={}", event.toolName(), e);
        }
    }

    public List<ToolAuditRecord> find(Long userId, int limit) {
        String sql = """
                SELECT user_id, conversation_id, tool_name, tool_call_id, arguments, result, success, denied, error, duration_ms, occurred_at
                FROM tool_call_audit
                """;
        var query = jdbc.sql(userId == null ? sql + " ORDER BY occurred_at DESC LIMIT :k" : sql + " WHERE user_id = :uid ORDER BY occurred_at DESC LIMIT :k");
        if (userId != null) {
            query = query.param("uid", userId);
        }
        return query.param("k", limit)
                .query((rs, rowNum) -> new ToolAuditRecord(
                        rs.getObject("user_id", Long.class),
                        rs.getString("conversation_id"),
                        rs.getString("tool_name"),
                        rs.getString("tool_call_id"),
                        rs.getString("arguments"),
                        rs.getString("result"),
                        rs.getBoolean("success"),
                        rs.getBoolean("denied"),
                        rs.getString("error"),
                        rs.getLong("duration_ms"),
                        rs.getTimestamp("occurred_at").getTime()))
                .list();
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() > max ? text.substring(0, max) + "…" : text;
    }
}
