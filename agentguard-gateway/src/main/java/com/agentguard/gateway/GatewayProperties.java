package com.agentguard.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties("gateway")
public class GatewayProperties {

    /** JWT 密钥（与运行时一致）。 */
    private String jwtSecret = "agentguard-demo-secret-key-change-me-0123456789";

    /** 免鉴权路径前缀。 */
    private List<String> whitelist = List.of("/api/auth/login", "/actuator", "/favicon.ico");

    /** 路由表：路径前缀 → 上游 baseUrl（前缀重写规则在 GatewayRoutes 中）。 */
    private Map<String, String> routes = new LinkedHashMap<>(Map.of(
            "/api/runtime/", "http://localhost:8080",
            "/api/knowledge/", "http://localhost:8103",
            "/api/eval/", "http://localhost:8200"));

    /** 每分钟请求数上限（按 用户+前缀 维度）。 */
    private int rateLimitPerMinute = 60;

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public List<String> getWhitelist() {
        return whitelist;
    }

    public void setWhitelist(List<String> whitelist) {
        this.whitelist = whitelist;
    }

    public Map<String, String> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, String> routes) {
        this.routes = routes;
    }

    public int getRateLimitPerMinute() {
        return rateLimitPerMinute;
    }

    public void setRateLimitPerMinute(int rateLimitPerMinute) {
        this.rateLimitPerMinute = rateLimitPerMinute;
    }
}
