package com.agentguard.evaluate;

import com.fasterxml.jackson.databind.ObjectMapper;

/** JSON 小工具。 */
final class Json {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {
    }

    static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
