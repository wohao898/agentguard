package com.agentguard.runtime.memory;

import java.util.ArrayList;
import java.util.List;

/**
 * 会话历史纯函数工具（改编自团队导购项目，语义保持一致）。
 * 历史以 "U\t"/"A\t" 前缀文本行存入图 state，替代 Message 对象：
 * checkpoint 反序列化安全、摘要折叠简单。
 */
public final class ConversationMemory {

    private ConversationMemory() {
    }

    public static List<String> append(List<String> history, String userText, String answerText) {
        List<String> next = new ArrayList<>(history);
        next.add("U\t" + userText);
        next.add("A\t" + answerText);
        return next;
    }

    public static List<String> tail(List<String> history, int n) {
        if (history.size() <= n) {
            return history;
        }
        return history.subList(history.size() - n, history.size());
    }

    public static String toText(List<String> history) {
        return String.join("\n", history);
    }

    /** 是否需要把旧对话折叠为摘要。 */
    public static boolean shouldSummarize(int size, int threshold) {
        return size >= threshold * 2;
    }

    /** 摘要折叠起点（保留最近 threshold 条）。 */
    public static int keepFrom(int size, int threshold) {
        return Math.max(0, size - threshold);
    }
}
