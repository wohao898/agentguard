package com.agentguard.runtime.security;

import com.agentguard.runtime.config.RuntimeProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SecurityConfig implements WebMvcConfigurer {

    private final JwtService jwtService;
    private final StringRedisTemplate redis;

    public SecurityConfig(JwtService jwtService, StringRedisTemplate redis) {
        this.jwtService = jwtService;
        this.redis = redis;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new JwtVerifyInterceptor(jwtService, redis))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/actuator/**");
    }
}
