package com.agentguard.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * 全局鉴权过滤器（改编自团队微服务体系网关的 JwtAuthFilter，信任链语义一致）：
 * 1. 先剥离客户端伪造的 X-User-Id 头（白名单路径同样剥离）；
 * 2. 白名单放行；
 * 3. 解析 Bearer token（一次解析复用 claims）；
 * 4. 响应式 Redis 校验登出黑名单（blacklist:{jti}，不阻塞 EventLoop）；
 * 5. 注入可信 X-User-Id 头，下游只信任这一处。
 */
@Component
public class JwtAuthFilter implements WebFilter {

    public static final String USER_ID_HEADER = "X-User-Id";
    private static final String BLACKLIST_PREFIX = "blacklist:";

    private final SecretKey key;
    private final List<String> whitelist;
    private final ReactiveStringRedisTemplate redis;

    public JwtAuthFilter(GatewayProperties properties, ReactiveStringRedisTemplate redis) {
        this.key = Keys.hmacShaKeyFor(properties.getJwtSecret().getBytes(StandardCharsets.UTF_8));
        this.whitelist = properties.getWhitelist();
        this.redis = redis;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getRequest().getHeaders().remove(USER_ID_HEADER);
        String path = exchange.getRequest().getPath().value();
        if (whitelist.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }
        String auth = exchange.getRequest().getHeaders().getFirst("Authorization");
        String token = null;
        if (auth != null && auth.startsWith("Bearer ")) {
            token = auth.substring(7).trim();
        } else {
            // EventSource 无法携带自定义请求头：SSE 走 token 查询参数回退
            token = exchange.getRequest().getQueryParams().getFirst("token");
        }
        if (token == null || token.isBlank()) {
            return unauthorized(exchange, "缺少访问令牌");
        }
        Long userId;
        String jti;
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            userId = claims.get("uid", Number.class) != null
                    ? ((Number) claims.get("uid")).longValue() : null;
            jti = claims.getId();
        } catch (Exception e) {
            return unauthorized(exchange, "访问令牌无效或已过期");
        }
        if (userId == null) {
            return unauthorized(exchange, "访问令牌无效或已过期");
        }
        String finalJti = jti;
        return redis.hasKey(BLACKLIST_PREFIX + jti)
                .flatMap(blacklisted -> {
                    if (Boolean.TRUE.equals(blacklisted)) {
                        return unauthorized(exchange, "访问令牌已注销");
                    }
                    var mutated = exchange.getRequest().mutate()
                            .header(USER_ID_HEADER, String.valueOf(userId))
                            .build();
                    return chain.filter(exchange.mutate().request(mutated).build());
                })
                .onErrorResume(e -> unauthorized(exchange, "鉴权依赖暂不可用"));
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = ("{\"code\":401,\"message\":\"" + message + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
