package com.agentguard.tool.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import jakarta.annotation.PreDestroy;
import java.net.InetAddress;

/**
 * Nacos MCP Registry 注册器：服务启动时把自身注册为持久实例，
 * 元数据携带 mcp 标记与 SSE 路径；关闭时反注册。
 * 通过 Nacos HTTP OpenAPI 实现，不引入 Nacos 客户端 SDK——
 * 保持 MCP 工具服务极简（这也是“以 Nacos 为 MCP Registry”方案的配套件）。
 */
@Component
public class NacosRegistrar {

    private static final Logger log = LoggerFactory.getLogger(NacosRegistrar.class);

    private final RestClient nacos;
    private final String serviceName;
    private final int port;
    private volatile boolean registered;

    public NacosRegistrar(@Value("${nacos.url}") String nacosUrl,
                          @Value("${nacos.service-name}") String serviceName,
                          @Value("${server.port}") int port) {
        this.nacos = RestClient.builder().baseUrl(nacosUrl).build();
        this.serviceName = serviceName;
        this.port = port;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void register() {
        try {
            String ip = InetAddress.getLocalHost().getHostAddress();
            nacos.put().uri(uriBuilder -> uriBuilder
                            .path("/nacos/v1/ns/instance")
                            .queryParam("serviceName", serviceName)
                            .queryParam("ip", ip)
                            .queryParam("port", port)
                            .queryParam("ephemeral", false)
                            .queryParam("healthy", true)
                            .queryParam("enabled", true)
                            .queryParam("metadata", "{\"mcp\":\"true\",\"mcp.ssePath\":\"/sse\"}")
                            .build())
                    .retrieve().toBodilessEntity();
            registered = true;
            log.info("已注册到 Nacos MCP Registry：{} @ {}:{}", serviceName, ip, port);
        } catch (Exception e) {
            log.error("Nacos 注册失败 {}（服务仍可直连使用）", serviceName, e);
        }
    }

    @Scheduled(fixedDelay = 10_000)
    public void heartbeat() {
        if (!registered) {
            register();
        }
    }

    @PreDestroy
    public void deregister() {
        if (!registered) {
            return;
        }
        try {
            String ip = InetAddress.getLocalHost().getHostAddress();
            nacos.delete().uri(uriBuilder -> uriBuilder
                            .path("/nacos/v1/ns/instance")
                            .queryParam("serviceName", serviceName)
                            .queryParam("ip", ip)
                            .queryParam("port", port)
                            .build())
                    .retrieve().toBodilessEntity();
            log.info("已从 Nacos 反注册：{}", serviceName);
        } catch (Exception e) {
            log.warn("Nacos 反注册失败 {}", serviceName, e);
        }
    }
}
