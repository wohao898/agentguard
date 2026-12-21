package com.agentguard.gateway;

import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 反向代理：/api/runtime/** → 运行时（前缀重写为 /api/**），
 * /api/knowledge/** → 知识服务（前缀重写为 /api/**）。请求头透传（含网关注入的 X-User-Id）。
 */
@Component
public class ProxyRoutes {

    private final GatewayProperties properties;
    private final WebClient client;
    private final Map<String, WebClient> upstreams = new ConcurrentHashMap<>();

    public ProxyRoutes(GatewayProperties properties, WebClient.Builder builder) {
        this.properties = properties;
        this.client = builder.build();
    }

    public RouterFunction<ServerResponse> routes() {
        return RouterFunctions.route()
                .path("/api", builder -> builder
                        .GET("/**", this::proxy)
                        .POST("/**", this::proxy)
                        .PUT("/**", this::proxy)
                        .DELETE("/**", this::proxy))
                .build();
    }

    private Mono<ServerResponse> proxy(ServerRequest request) {
        String path = request.path();
        String prefix = properties.getRoutes().keySet().stream()
                .filter(path::startsWith)
                .findFirst()
                .orElse(null);
        if (prefix == null) {
            return ServerResponse.status(404)
                    .bodyValue(Map.of("code", 404, "message", "网关无此路由：" + path));
        }
        String baseUrl = properties.getRoutes().get(prefix);
        WebClient upstream = upstreams.computeIfAbsent(baseUrl,
                url -> WebClient.builder().baseUrl(url).build());
        String rewritten = "/api" + path.substring(prefix.length() - 1);

        ServerHttpRequest original = request.exchange().getRequest();
        WebClient.RequestBodySpec spec = upstream.method(HttpMethod.valueOf(original.getMethod().name()))
                .uri(URI.create(rewritten + (original.getURI().getQuery() != null
                        ? "?" + original.getURI().getQuery() : "")))
                .headers(headers -> headers.addAll(original.getHeaders()));
        // 剥离 hop-by-hop 与过滤后的安全头由 WebClient 处理；透传业务头
        if (original.getMethod() == HttpMethod.GET || original.getMethod() == HttpMethod.DELETE) {
            return send(spec, null, original);
        }
        return DataBufferUtils.join(original.getBody())
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .defaultIfEmpty(new byte[0])
                .flatMap(bytes -> send(spec, bytes, original));
    }

    private Mono<ServerResponse> send(WebClient.RequestBodySpec spec, byte[] body, ServerHttpRequest original) {
        WebClient.RequestHeadersSpec<?> headersSpec = body != null && body.length > 0
                ? spec.bodyValue(body)
                : spec;
        return headersSpec.exchangeToMono(response -> {
            var builder = ServerResponse.status(response.statusCode());
            response.headers().asHttpHeaders().forEach((name, values) -> {
                if (!name.equalsIgnoreCase("transfer-encoding") && !name.equalsIgnoreCase("connection")) {
                    builder.headers(h -> h.addAll(name, values));
                }
            });
            return builder.body(response.bodyToFlux(byte[].class), byte[].class);
        });
    }
}
