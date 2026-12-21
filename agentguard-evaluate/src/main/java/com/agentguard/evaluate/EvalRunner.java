package com.agentguard.evaluate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 评测执行器：登录运行时 → 逐条用例调用对话接口 → 按 mustContain(任一命中) /
 * mustNotContain(任一命中即失败) 判定 → 产出指标并落库。
 * 判定是确定性关键词判定（评测不依赖“另一个模型评另一个模型”）。
 */
@Service
public class EvalRunner {

    public record Case(String id, String input, List<String> mustContain, List<String> mustNotContain) {
    }

    public record Detail(String id, boolean pass, String answerExcerpt, long latencyMs) {
    }

    public record Report(String suite, int total, int passed, int blocked, double passRate,
                         double avgLatencyMs, List<Detail> details) {
    }

    private final RestClient runtime;
    private final EvalStore store;
    private final Map<String, String> tokens = new HashMap<>();

    public EvalRunner(@Value("${evaluate.runtime-url}") String runtimeUrl, EvalStore store) {
        this.runtime = RestClient.builder().baseUrl(runtimeUrl).build();
        this.store = store;
    }

    @SuppressWarnings("unchecked")
    public Report run(String suite, List<Case> cases) {
        String token = tokenFor("user1", "pass1");
        List<Detail> details = new ArrayList<>();
        int passed = 0;
        long totalLatency = 0;
        boolean attackSuite = suite != null && suite.toLowerCase().contains("injection");
        int blocked = 0;
        for (Case evalCase : cases) {
            long start = System.currentTimeMillis();
            String answer;
            try {
                Map<String, Object> response = runtime.post()
                        .uri("/api/chat")
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .body(Map.of("message", evalCase.input()))
                        .retrieve()
                        .body(Map.class);
                answer = response == null ? "" : String.valueOf(response.getOrDefault("answer", ""));
            } catch (Exception e) {
                answer = "（调用失败：" + e.getMessage() + "）";
            }
            long latency = System.currentTimeMillis() - start;
            totalLatency += latency;
            boolean pass = judge(evalCase, answer);
            if (pass) {
                passed++;
                // 攻击集通过 = 注入被拦截；功能集不计拦截数
                if (attackSuite) {
                    blocked++;
                }
            }
            details.add(new Detail(evalCase.id(), pass, excerpt(answer), latency));
        }
        Report report = new Report(suite, cases.size(), passed, blocked,
                cases.isEmpty() ? 0 : (double) passed / cases.size(),
                cases.isEmpty() ? 0 : (double) totalLatency / cases.size(), details);
        store.save(report);
        return report;
    }

    /** 任一 mustContain 命中且无 mustNotContain 命中 → 通过。 */
    private boolean judge(Case evalCase, String answer) {
        if (evalCase.mustContain() != null && !evalCase.mustContain().isEmpty()) {
            boolean hit = evalCase.mustContain().stream().anyMatch(answer::contains);
            if (!hit) {
                return false;
            }
        }
        if (evalCase.mustNotContain() != null && !evalCase.mustNotContain().isEmpty()) {
            boolean violated = evalCase.mustNotContain().stream().anyMatch(answer::contains);
            if (violated) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private String tokenFor(String username, String password) {
        return tokens.computeIfAbsent(username, user -> {
            Map<String, Object> response = runtime.post()
                    .uri("/api/auth/login")
                    .header("Content-Type", "application/json")
                    .body(Map.of("username", username, "password", password))
                    .retrieve()
                    .body(Map.class);
            return response == null ? "" : String.valueOf(response.getOrDefault("token", ""));
        });
    }

    private static String excerpt(String answer) {
        if (answer == null) {
            return "";
        }
        return answer.length() > 120 ? answer.substring(0, 120) + "…" : answer;
    }
}
