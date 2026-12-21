package com.agentguard.runtime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties("agentguard")
public class RuntimeProperties {

    /** Nacos 地址（工具注册中心，HTTP OpenAPI 访问）。 */
    private String nacosUrl = "http://localhost:8848";

    /** 参与编排的 MCP 工具服务名（在 Nacos 中注册的服务名）。 */
    private List<String> toolServices = new ArrayList<>(List.of(
            "agentguard-tool-order", "agentguard-tool-media", "agentguard-knowledge"));

    /** 工具目录刷新周期（秒）。 */
    private int catalogRefreshSeconds = 15;

    /** MCP SSE 端点路径（各工具服务一致）。 */
    private String mcpSsePath = "/sse";

    /** JWT 密钥（生产从配置中心/环境变量注入）。 */
    private String jwtSecret = "agentguard-demo-secret-key-change-me-0123456789";

    /** JWT 有效期（秒）。 */
    private long jwtTtlSeconds = 7200;

    /** 演示用户（生产接真实用户体系）。 */
    private List<DemoUser> demoUsers = new ArrayList<>(List.of(
            new DemoUser(1001L, "user1", "pass1", "演示用户甲"),
            new DemoUser(1002L, "user2", "pass2", "演示用户乙")));

    /** 记忆设置。 */
    private Memory memory = new Memory();

    /** 知识检索服务直连地址（编排器检索控制环使用）。 */
    private String knowledgeBaseUrl = "http://localhost:8103";

    public record DemoUser(long userId, String username, String password, String displayName) {
    }

    public static class Memory {
        private int recentMessages = 10;
        private int recallTopK = 3;
        private int extractEveryTurns = 3;
        private boolean longTermEnabled = true;

        public int getRecentMessages() {
            return recentMessages;
        }

        public void setRecentMessages(int recentMessages) {
            this.recentMessages = recentMessages;
        }

        public int getRecallTopK() {
            return recallTopK;
        }

        public void setRecallTopK(int recallTopK) {
            this.recallTopK = recallTopK;
        }

        public int getExtractEveryTurns() {
            return extractEveryTurns;
        }

        public void setExtractEveryTurns(int extractEveryTurns) {
            this.extractEveryTurns = extractEveryTurns;
        }

        public boolean isLongTermEnabled() {
            return longTermEnabled;
        }

        public void setLongTermEnabled(boolean longTermEnabled) {
            this.longTermEnabled = longTermEnabled;
        }
    }

    public String getNacosUrl() {
        return nacosUrl;
    }

    public void setNacosUrl(String nacosUrl) {
        this.nacosUrl = nacosUrl;
    }

    public List<String> getToolServices() {
        return toolServices;
    }

    public void setToolServices(List<String> toolServices) {
        this.toolServices = toolServices;
    }

    public int getCatalogRefreshSeconds() {
        return catalogRefreshSeconds;
    }

    public void setCatalogRefreshSeconds(int catalogRefreshSeconds) {
        this.catalogRefreshSeconds = catalogRefreshSeconds;
    }

    public String getMcpSsePath() {
        return mcpSsePath;
    }

    public void setMcpSsePath(String mcpSsePath) {
        this.mcpSsePath = mcpSsePath;
    }

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public long getJwtTtlSeconds() {
        return jwtTtlSeconds;
    }

    public void setJwtTtlSeconds(long jwtTtlSeconds) {
        this.jwtTtlSeconds = jwtTtlSeconds;
    }

    public List<DemoUser> getDemoUsers() {
        return demoUsers;
    }

    public void setDemoUsers(List<DemoUser> demoUsers) {
        this.demoUsers = demoUsers;
    }

    public Memory getMemory() {
        return memory;
    }

    public void setMemory(Memory memory) {
        this.memory = memory;
    }

    public String getKnowledgeBaseUrl() {
        return knowledgeBaseUrl;
    }

    public void setKnowledgeBaseUrl(String knowledgeBaseUrl) {
        this.knowledgeBaseUrl = knowledgeBaseUrl;
    }
}
