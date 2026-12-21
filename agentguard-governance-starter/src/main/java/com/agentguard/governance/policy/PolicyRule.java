package com.agentguard.governance.policy;

import java.util.List;

/**
 * 一条参数级治理规则：对匹配 {@code toolPattern}（正则）的工具，
 * 校验参数 {@code param} 是否满足 {@code paramRules}。
 */
public class PolicyRule {

    /** 工具名匹配模式（正则），如 create_order、refund_.*。 */
    private String toolPattern;

    /** 规则说明，写进审计与拒绝理由。 */
    private String description = "";

    private List<ParamRule> paramRules = List.of();

    public enum Op {
        /** 数值上限（含）。 */
        MAX,
        /** 数值下限（含）。 */
        MIN,
        /** 必填非空。 */
        REQUIRED,
        /** 整体匹配正则。 */
        REGEX,
        /** 取值必须 in values。 */
        ENUM
    }

    public record ParamRule(String param, Op op, String value, List<String> values, String message) {
    }

    public String getToolPattern() {
        return toolPattern;
    }

    public void setToolPattern(String toolPattern) {
        this.toolPattern = toolPattern;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<ParamRule> getParamRules() {
        return paramRules;
    }

    public void setParamRules(List<ParamRule> paramRules) {
        this.paramRules = paramRules;
    }
}
