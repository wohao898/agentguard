package com.agentguard.knowledge;

import java.util.ArrayList;
import java.util.List;

/** Markdown 分块：按标题切分、相邻小节合并到目标块大小。 */
public final class MarkdownChunker {

    private MarkdownChunker() {
    }

    public static List<String> chunk(String markdown, int targetSize) {
        List<String> sections = splitByHeading(markdown == null ? "" : markdown);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String section : sections) {
            if (current.length() > 0 && current.length() + section.length() > targetSize) {
                chunks.add(current.toString().strip());
                current.setLength(0);
            }
            if (section.length() > targetSize * 2) {
                // 单节过长：按段落硬切
                flushOversized(section, targetSize, chunks);
            } else {
                current.append(section).append("\n\n");
            }
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString().strip());
        }
        return chunks.stream().filter(c -> !c.isBlank()).toList();
    }

    private static List<String> splitByHeading(String markdown) {
        List<String> sections = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : markdown.split("\n", -1)) {
            if ((line.startsWith("# ") || line.startsWith("## ")) && !current.isEmpty()) {
                sections.add(current.toString());
                current.setLength(0);
            }
            current.append(line).append('\n');
        }
        if (!current.isEmpty()) {
            sections.add(current.toString());
        }
        return sections.stream().filter(s -> !s.isBlank()).toList();
    }

    private static void flushOversized(String section, int targetSize, List<String> chunks) {
        StringBuilder piece = new StringBuilder();
        for (String paragraph : section.split("\n\n")) {
            if (piece.length() + paragraph.length() > targetSize && !piece.isEmpty()) {
                chunks.add(piece.toString().strip());
                piece.setLength(0);
            }
            piece.append(paragraph).append("\n\n");
        }
        if (!piece.isEmpty()) {
            chunks.add(piece.toString().strip());
        }
    }
}
