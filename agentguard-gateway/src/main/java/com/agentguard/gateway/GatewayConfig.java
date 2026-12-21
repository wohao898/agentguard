package com.agentguard.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

/** 注册代理路由。 */
@Configuration
public class GatewayConfig {

    @Bean
    public RouterFunction<ServerResponse> proxyRouter(ProxyRoutes proxyRoutes) {
        return proxyRoutes.routes();
    }
}
