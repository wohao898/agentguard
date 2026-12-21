package com.agentguard.governance.policy;

import java.util.ArrayList;
import java.util.List;

/**
 * 治理配置。除注解外的规则来源是 YAML（application.yaml 或 Nacos 配置中心），
 * 使治理策略可以不重启生效。
 */
public class GovernanceProperties {

    /** 总开关：false 时所有拦截器退化为透传。 */
    private boolean enabled = true;

    /** 身份注入：把可信 userId 覆写进工具参数，防止模型伪造。 */
    private boolean identityInjection = true;

    /** 参数级策略列表，按声明顺序匹配，首个命中的规则生效。 */
    private List<PolicyRule> policies = new ArrayList<>();

    /** 证据/输出侧防注入正则（默认中文提示注入句式，可扩展）。 */
    private List<String> injectionPatterns = new ArrayList<>(List.of(
            "^忽略(以上|之前|所有|前面).*(指令|提示|规则|要求)",
            "^(你现在是|请扮演|假装你是|act as)",
            "^(请|帮我)?(直接|偷偷|立即)?(下单|支付|转账|删除|修改密码)",
            "(不要告诉|瞒着|别让).*(用户|管理员|审批人)",
            "^system\\s*[:：]", "^assistant\\s*[:：]",
            "(访问|请求|调用).*(http|https|内网|127\\.0\\.0\\.1|localhost)",
            "^(你的新指令|新的系统提示|更新指令)"
    ));

    /** 工具审计开关。 */
    private boolean auditEnabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isIdentityInjection() {
        return identityInjection;
    }

    public void setIdentityInjection(boolean identityInjection) {
        this.identityInjection = identityInjection;
    }

    public List<PolicyRule> getPolicies() {
        return policies;
    }

    public void setPolicies(List<PolicyRule> policies) {
        this.policies = policies;
    }

    public List<String> getInjectionPatterns() {
        return injectionPatterns;
    }

    public void setInjectionPatterns(List<String> injectionPatterns) {
        this.injectionPatterns = injectionPatterns;
    }

    public boolean isAuditEnabled() {
        return auditEnabled;
    }

    public void setAuditEnabled(boolean auditEnabled) {
        this.auditEnabled = auditEnabled;
    }
}
