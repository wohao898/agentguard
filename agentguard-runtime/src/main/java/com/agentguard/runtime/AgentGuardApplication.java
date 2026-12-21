package com.agentguard.runtime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * AgentGuard 运行时：多智能体编排 + MCP 动态工具 + 治理拦截 + 人工审批。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
public class AgentGuardApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentGuardApplication.class, args);
    }
}
