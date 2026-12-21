package com.agentguard.governance.guard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 引用编号守卫：回答中 [n] 引用必须落在 1..available 范围内，
 * 越界引用被移除（防止模型编造“看似有据可查”的出处）。
 */
public class CitationGuard {

    private static final Pattern CITATION = Pattern.compile("\\[(\\d+)]");

    public record Result(String text, boolean removedInvalid) {
    }

    public Result validate(String answer, int availableCount) {
        if (answer == null || availableCount <= 0) {
            return new Result(answer, false);
        }
        Matcher matcher = CITATION.matcher(answer);
        StringBuilder cleaned = new StringBuilder();
        boolean removed = false;
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            boolean valid = index >= 1 && index <= availableCount;
            matcher.appendReplacement(cleaned, Matcher.quoteReplacement(valid ? matcher.group() : ""));
            removed |= !valid;
        }
        matcher.appendTail(cleaned);
        return new Result(cleaned.toString(), removed);
    }
}
