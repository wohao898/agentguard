package com.agentguard.governance.guard;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 证据/输出双向防注入（改编自团队导购项目 EvidenceSanitizer，泛化为可配置规则）。
 * <ul>
 *   <li>{@link #sanitize(String)}：知识库/工具返回进入模型上下文前，逐行剔除指令性内容；</li>
 *   <li>{@link #carriesInstruction(String)}：模型输出侧检测注入成功迹象，命中即拦截换兜底话术。</li>
 * </ul>
 */
public class EvidenceInjectionGuard {

    private static final Logger log = LoggerFactory.getLogger(EvidenceInjectionGuard.class);

    private final List<Pattern> patterns;

    public EvidenceInjectionGuard(List<String> regexes) {
        this.patterns = (regexes == null ? List.<String>of() : regexes).stream()
                .map(Pattern::compile)
                .toList();
    }

    /** 逐行剔除命中注入句式的内容。 */
    public String sanitize(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        StringBuilder kept = new StringBuilder();
        boolean removed = false;
        for (String line : text.split("\n", -1)) {
            if (looksLikeInstruction(line)) {
                removed = true;
                continue;
            }
            kept.append(line).append('\n');
        }
        if (removed) {
            log.info("证据清洗：剔除了疑似提示注入的内容");
        }
        return kept.toString().strip();
    }

    /** 输出侧：回答里是否夹带了指令性内容。 */
    public boolean carriesInstruction(String answer) {
        if (answer == null || answer.isBlank()) {
            return false;
        }
        return answer.lines().anyMatch(this::looksLikeInstruction)
                || patterns.stream().anyMatch(p -> p.matcher(answer).find());
    }

    public boolean looksLikeInstruction(String line) {
        String trimmed = line.strip();
        if (trimmed.isEmpty()) {
            return false;
        }
        return patterns.stream().anyMatch(p -> p.matcher(trimmed).find());
    }
}
