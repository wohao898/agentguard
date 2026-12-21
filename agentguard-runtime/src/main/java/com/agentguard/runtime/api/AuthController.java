package com.agentguard.runtime.api;

import com.agentguard.runtime.config.RuntimeProperties;
import com.agentguard.runtime.security.JwtService;
import com.agentguard.runtime.security.JwtVerifyInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/** 登录/登出。演示用户来自配置；生产环境接真实用户体系。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JwtService jwtService;
    private final JwtVerifyInterceptor verifier;
    private final RuntimeProperties properties;

    public AuthController(JwtService jwtService, StringRedisTemplate redis, RuntimeProperties properties) {
        this.jwtService = jwtService;
        this.verifier = new JwtVerifyInterceptor(jwtService, redis);
        this.properties = properties;
    }

    public record LoginRequest(String username, String password) {
    }

    public record LoginResponse(long userId, String displayName, String token, long expiresAt) {
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest request) {
        var user = properties.getDemoUsers().stream()
                .filter(u -> u.username().equals(request.username())
                        && u.password().equals(request.password()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误"));
        JwtService.IssuedToken token = jwtService.issue(user.userId());
        return new LoginResponse(user.userId(), user.displayName(), token.token(),
                token.expiresAt().toEpochMilli());
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            String token = auth.substring(7).trim();
            jwtService.jtiOf(token).ifPresent(jti -> verifier.blacklist(jti, Duration.ofSeconds(3600)));
        }
        return Map.of("code", 0, "message", "ok");
    }
}
