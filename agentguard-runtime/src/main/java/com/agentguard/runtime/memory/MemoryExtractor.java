package com.agentguard.runtime.memory;

import com.agentguard.runtime.config.RuntimeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 长期记忆抽取：每 N 轮对话异步执行，从最近对话中抽取用户偏好并入库。
 * 抽取失败静默（记忆是增强能力，不能阻塞对话）。
 */
@Component
public class MemoryExtractor {

    private static final Logger log = LoggerFactory.getLogger(MemoryExtractor.class);

    private final ChatModel chatModel;
    private final LongTermMemoryStore store;
    private final RuntimeProperties properties;

    public MemoryExtractor(ChatModel chatModel, LongTermMemoryStore store, RuntimeProperties properties) {
        this.chatModel = chatModel;
        this.store = store;
        this.properties = properties;
    }

    @Async
    public void extractAsync(long userId, String conversationId, List<String> history) {
        try {
            if (!properties.getMemory().isLongTermEnabled() || history.isEmpty()) {
                return;
            }
            String extracted = com.agentguard.runtime.core.Chat.ask(chatModel, """
                    你是用户偏好抽取器。从对话中提炼值得长期记住的用户偏好/事实（预算范围、课程类别、使用习惯等），
                    每条一行，最多 3 行；没有值得记的就输出空。只输出内容本身。
                    """, ConversationMemory.toText(history));
            for (String line : extracted.strip().lines().filter(l -> !l.isBlank()).limit(3).toList()) {
                store.remember(userId, line.strip(), conversationId);
            }
        } catch (Exception e) {
            log.warn("长期记忆抽取失败 userId={}", userId, e);
        }
    }
}
