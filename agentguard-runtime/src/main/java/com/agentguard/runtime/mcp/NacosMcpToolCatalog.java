package com.agentguard.runtime.mcp;

import com.agentguard.runtime.config.RuntimeProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nacos MCP 工具目录：以 Nacos 命名服务为 MCP Registry。
 * <ul>
 *   <li>工具服务启动时把自身的 SSE 端点注册到 Nacos（元数据 mcp=true）；</li>
 *   <li>本目录周期性拉取健康实例，动态建立/断开 MCP SSE 客户端，收集全部工具；</li>
 *   <li>目录变化（工具上下线）会提升版本号，运行时据此重建编排图，实现“不重启 Agent 的工具热插拔”。</li>
 * </ul>
 */
@Component
public class NacosMcpToolCatalog {

    private static final Logger log = LoggerFactory.getLogger(NacosMcpToolCatalog.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public record CatalogEntry(String service, String url, List<String> tools) {
    }

    public record Snapshot(long version, List<CatalogEntry> entries) {
    }

    private record Instance(McpSyncClient client, List<ToolCallback> callbacks, List<String> toolNames) {
    }

    private final RuntimeProperties properties;
    private final RestClient nacos;
    private final Map<String, Instance> instances = new ConcurrentHashMap<>();
    private volatile long version = 0;

    public NacosMcpToolCatalog(RuntimeProperties properties) {
        this.properties = properties;
        this.nacos = RestClient.builder().baseUrl(properties.getNacosUrl()).build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        refresh();
    }

    @Scheduled(fixedDelayString = "#{${agentguard.catalog-refresh-seconds:15} * 1000}")
    public void scheduledRefresh() {
        refresh();
    }

    /** 拉取各工具服务的健康实例并同步本地 MCP 客户端集合。 */
    public synchronized Snapshot refresh() {
        boolean changed = false;
        Map<String, Instance> next = new ConcurrentHashMap<>();
        for (String service : properties.getToolServices()) {
            for (String url : discover(service)) {
                String key = service + "|" + url;
                Instance existing = instances.get(key);
                if (existing != null) {
                    next.put(key, existing);
                    continue;
                }
                Instance fresh = connect(service, url);
                if (fresh != null) {
                    next.put(key, fresh);
                    changed = true;
                    log.info("MCP 工具上线：service={} url={} tools={}", service, url, fresh.toolNames());
                }
            }
        }
        for (Map.Entry<String, Instance> entry : instances.entrySet()) {
            if (!next.containsKey(entry.getKey())) {
                closeQuietly(entry.getValue());
                changed = true;
                log.info("MCP 工具下线：{}", entry.getKey());
            }
        }
        instances.clear();
        instances.putAll(next);
        if (changed) {
            version++;
        }
        return snapshot();
    }

    /** 当前全部可用工具（供 ReactAgent 装配）。 */
    public List<ToolCallback> allToolCallbacks() {
        List<ToolCallback> all = new ArrayList<>();
        instances.values().forEach(instance -> all.addAll(instance.callbacks()));
        return all;
    }

    public Snapshot snapshot() {
        List<CatalogEntry> entries = new ArrayList<>();
        instances.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> entries.add(new CatalogEntry(
                        serviceOf(entry.getKey()), urlOf(entry.getKey()), entry.getValue().toolNames())));
        return new Snapshot(version, entries);
    }

    private List<String> discover(String service) {
        try {
            JsonNode body = nacos.get()
                    .uri("/nacos/v1/ns/instance/list?serviceName={service}&healthyOnly=true", service)
                    .retrieve().body(JsonNode.class);
            List<String> urls = new ArrayList<>();
            if (body != null && body.path("hosts").isArray()) {
                for (JsonNode host : body.path("hosts")) {
                    if (host.path("healthy").asBoolean(false)) {
                        urls.add("http://" + host.path("ip").asText() + ":" + host.path("port").asInt());
                    }
                }
            }
            return urls;
        } catch (Exception e) {
            log.warn("Nacos 服务发现失败 service={} err={}", service, e.getMessage());
            return List.of();
        }
    }

    private Instance connect(String service, String url) {
        try {
            HttpClientSseClientTransport transport = HttpClientSseClientTransport.builder(url)
                    .sseEndpoint(properties.getMcpSsePath())
                    .build();
            McpSyncClient client = McpClient.sync(transport)
                    .requestTimeout(Duration.ofSeconds(10))
                    .build();
            client.initialize();
            List<ToolCallback> callbacks = McpToolCallback.of(client, client.listTools().tools());
            List<String> names = callbacks.stream()
                    .map(callback -> callback.getToolDefinition().name())
                    .toList();
            return new Instance(client, callbacks, names);
        } catch (Exception e) {
            log.warn("MCP 连接失败 service={} url={} err={}", service, url, e.getMessage());
            return null;
        }
    }

    private static void closeQuietly(Instance instance) {
        try {
            instance.client().close();
        } catch (Exception ignored) {
            // 关闭失败不影响目录刷新
        }
    }

    private static String serviceOf(String key) {
        int split = key.indexOf('|');
        return split < 0 ? key : key.substring(0, split);
    }

    private static String urlOf(String key) {
        int split = key.indexOf('|');
        return split < 0 ? key : key.substring(split + 1);
    }
}
