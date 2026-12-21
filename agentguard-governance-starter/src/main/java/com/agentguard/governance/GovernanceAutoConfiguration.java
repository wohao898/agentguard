package com.agentguard.governance;

import com.agentguard.governance.audit.ToolAuditInterceptor;
import com.agentguard.governance.guard.CitationGuard;
import com.agentguard.governance.guard.EvidenceInjectionGuard;
import com.agentguard.governance.interceptor.IdentityInjectionInterceptor;
import com.agentguard.governance.interceptor.ParamGuardInterceptor;
import com.agentguard.governance.interceptor.ToolResultGuardInterceptor;
import com.agentguard.governance.policy.GovernanceProperties;
import com.agentguard.governance.policy.PolicyEngine;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * AgentGuard 治理自动装配。宿主应用（任意基于 spring-ai-alibaba agent-framework 的应用）
 * 引入本 starter 后即可获得：可信身份注入、参数级策略、工具结果防注入与全链路审计；
 * 所有 Bean 可通过同名自定义 Bean 覆盖。
 */
@AutoConfiguration
@EnableConfigurationProperties(GovernanceProperties.class)
public class GovernanceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EvidenceInjectionGuard evidenceInjectionGuard(GovernanceProperties properties) {
        return new EvidenceInjectionGuard(properties.getInjectionPatterns());
    }

    @Bean
    @ConditionalOnMissingBean
    public CitationGuard citationGuard() {
        return new CitationGuard();
    }

    @Bean
    @ConditionalOnMissingBean
    public PolicyEngine policyEngine(GovernanceProperties properties) {
        return new PolicyEngine(properties.getPolicies());
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "agentguard.governance", name = "identity-injection",
            havingValue = "true", matchIfMissing = true)
    public IdentityInjectionInterceptor identityInjectionInterceptor() {
        return new IdentityInjectionInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean
    public ParamGuardInterceptor paramGuardInterceptor(PolicyEngine policyEngine) {
        return new ParamGuardInterceptor(policyEngine);
    }

    @Bean
    @ConditionalOnMissingBean
    public ToolResultGuardInterceptor toolResultGuardInterceptor(EvidenceInjectionGuard guard) {
        return new ToolResultGuardInterceptor(guard);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "agentguard.governance", name = "audit-enabled",
            havingValue = "true", matchIfMissing = true)
    public ToolAuditInterceptor toolAuditInterceptor(ObjectProvider<ApplicationEventPublisher> publisher) {
        ApplicationEventPublisher available = publisher.getIfAvailable();
        return new ToolAuditInterceptor(available != null ? available : event -> {
            // 无宿主事件通道时审计退化为丢弃（拦截器行为不变）
        });
    }
}
