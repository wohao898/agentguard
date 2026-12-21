package com.agentguard.runtime.api;

import com.fasterxml.jackson.databind.ObjectMapper;

/** SSE 负载序列化小工具（失败时退化为空对象，避免断流）。 */
final class JsonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonUtil() {
    }

    static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
