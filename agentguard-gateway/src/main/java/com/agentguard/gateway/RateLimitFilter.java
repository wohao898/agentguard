package com.agentguard.gateway;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Redis 固定窗口限流（用户+路由前缀维度）：INCR + 首次 EXPIRE。
 * 超限返回统一 429 JSON，与运行时降级文案风格一致。
 */
@Component
public class RateLimitFilter implements WebFilter {

    private static final String PREFIX = "ratelimit:";

    private final ReactiveStringRedisTemplate redis;
    private final GatewayProperties properties;

    public RateLimitFilter(ReactiveStringRedisTemplate redis, GatewayProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        String prefix = properties.getRoutes().keySet().stream()
                .filter(path::startsWith)
                .findFirst()
                .orElse("other");
        String identity = exchange.getRequest().getHeaders().getFirst(JwtAuthFilter.USER_ID_HEADER);
        if (identity == null) {
            identity = String.valueOf(exchange.getRequest().getRemoteAddress() == null ? "anon"
                    : exchange.getRequest().getRemoteAddress().getAddress().getHostAddress());
        }
        String key = PREFIX + identity + ":" + prefix;
        long window = Duration.ofMinutes(1).toSeconds();
        return redis.opsForValue().increment(key)
                .flatMap(count -> {
                    if (count != null && count == 1) {
                        return redis.expire(key, Duration.ofSeconds(window)).then(Mono.just(count));
                    }
                    return Mono.just(count == null ? 1L : count);
                })
                .flatMap(count -> {
                    if (count > properties.getRateLimitPerMinute()) {
                        return tooMany(exchange, count, properties.getRateLimitPerMinute());
                    }
                    return chain.filter(exchange);
                });
    }

    private Mono<Void> tooMany(ServerWebExchange exchange, long count, int limit) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = ("{\"code\":429,\"message\":\"请求过于频繁，请稍后再试\",\"current\":" + count
                + ",\"limit\":" + limit + "}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
