package com.agentguard.runtime.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.Optional;

/**
 * 运行时侧二次鉴权：解析 Bearer token → 校验 Redis 黑名单（登出的 jti，TTL=剩余有效期）
 * → 把可信 userId 放入请求属性。与网关鉴权互补：绕过网关直连也进不来。
 */
public class JwtVerifyInterceptor implements HandlerInterceptor {

    public static final String ATTR_USER_ID = "agentguard.userId";

    private static final String BLACKLIST_PREFIX = "blacklist:";

    private final JwtService jwtService;
    private final StringRedisTemplate redis;

    public JwtVerifyInterceptor(JwtService jwtService, StringRedisTemplate redis) {
        this.jwtService = jwtService;
        this.redis = redis;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String auth = request.getHeader("Authorization");
        String token = null;
        if (auth != null && auth.startsWith("Bearer ")) {
            token = auth.substring(7).trim();
        } else {
            // SSE 回退：EventSource 无法带自定义请求头
            token = request.getParameter("token");
        }
        if (token == null || token.isBlank()) {
            unauthorized(response, "缺少访问令牌");
            return false;
        }
        Optional<Long> userId = jwtService.verify(token);
        if (userId.isEmpty()) {
            unauthorized(response, "访问令牌无效或已过期");
            return false;
        }
        Optional<String> jti = jwtService.jtiOf(token);
        if (jti.isPresent() && Boolean.TRUE.equals(redis.hasKey(BLACKLIST_PREFIX + jti.get()))) {
            unauthorized(response, "访问令牌已注销");
            return false;
        }
        request.setAttribute(ATTR_USER_ID, userId.get());
        return true;
    }

    /** 登出：把 jti 拉黑到其自然过期时刻。 */
    public void blacklist(String jti, Duration ttl) {
        redis.opsForValue().set(BLACKLIST_PREFIX + jti, "1", ttl);
    }

    private static void unauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"" + message + "\"}");
    }
}
