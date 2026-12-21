package com.agentguard.governance.policy;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 参数级策略引擎。在权限策略（工具级 ALLOW/DENY/REVIEW）之下提供参数粒度的治理：
 * 例如 create_order 允许，但 quantity &gt; 5 判定违规拒绝；refund 仅允许 regex 匹配的订单号。
 * 拒绝由拦截器转为 permissionDenied 的工具响应，模型会如实收到拒绝原因。
 */
public class PolicyEngine {

    private static final Logger log = LoggerFactory.getLogger(PolicyEngine.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final List<CompiledRule> rules = new ArrayList<>();

    public PolicyEngine(List<PolicyRule> policies) {
        if (policies != null) {
            for (PolicyRule policy : policies) {
                rules.add(new CompiledRule(
                        Pattern.compile(policy.getToolPattern()),
                        policy.getDescription(),
                        policy.getParamRules()));
            }
        }
        log.info("治理策略引擎装载 {} 条参数规则", rules.size());
    }

    /** @return 违规说明列表；为空表示放行。 */
    public List<String> violations(String toolName, String argumentsJson) {
        List<String> violations = new ArrayList<>();
        for (CompiledRule rule : rules) {
            if (!rule.pattern().matcher(toolName).matches()) {
                continue;
            }
            Map<String, Object> args = parse(argumentsJson);
            for (PolicyRule.ParamRule param : rule.params()) {
                String violation = check(param, args);
                if (violation != null) {
                    violations.add(violation);
                }
            }
            if (!violations.isEmpty()) {
                break; // 首个命中规则即完成判定
            }
        }
        return violations;
    }

    private String check(PolicyRule.ParamRule param, Map<String, Object> args) {
        Object raw = args.get(param.param());
        String message = param.message() == null || param.message().isBlank()
                ? param.param() + " 不满足约束 " + param.op()
                : param.message();
        switch (param.op()) {
            case REQUIRED -> {
                if (raw == null || String.valueOf(raw).isBlank()) {
                    return message;
                }
            }
            case MAX -> {
                Number value = asNumber(raw);
                Number limit = asNumber(param.value());
                if (value != null && limit != null && value.doubleValue() > limit.doubleValue()) {
                    return message;
                }
            }
            case MIN -> {
                Number value = asNumber(raw);
                Number limit = asNumber(param.value());
                if (value != null && limit != null && value.doubleValue() < limit.doubleValue()) {
                    return message;
                }
            }
            case REGEX -> {
                if (raw == null || !Pattern.compile(param.value()).matcher(String.valueOf(raw)).matches()) {
                    return message;
                }
            }
            case ENUM -> {
                if (raw == null || param.values() == null || !param.values().contains(String.valueOf(raw))) {
                    return message;
                }
            }
        }
        return null;
    }

    private static Number asNumber(Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        if (raw instanceof String text && !text.isBlank()) {
            try {
                return Double.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    static Map<String, Object> parse(String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(argumentsJson, new TypeReference<>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private record CompiledRule(Pattern pattern, String description, List<PolicyRule.ParamRule> params) {
    }
}
