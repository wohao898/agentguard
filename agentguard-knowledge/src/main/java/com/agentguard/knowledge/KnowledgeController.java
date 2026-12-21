package com.agentguard.knowledge;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 知识服务 REST 面：
 * - /api/admin/knowledge/**：控制台管理（上传/重建/列表，走网关 JWT）；
 * - /api/internal/search：编排器检索控制环直连（内网通道）。
 */
@RestController
@RequestMapping("/api")
public class KnowledgeController {

    private final HybridRetriever retriever;
    private final KnowledgeIngestionService ingestionService;

    public KnowledgeController(HybridRetriever retriever, KnowledgeIngestionService ingestionService) {
        this.retriever = retriever;
        this.ingestionService = ingestionService;
    }

    public record SearchRequest(String query, Integer topK) {
    }

    @PostMapping("/internal/search")
    public Map<String, Object> internalSearch(@RequestBody SearchRequest request) {
        int topK = request.topK() == null || request.topK() <= 0 ? 5 : request.topK();
        List<HybridRetriever.Chunk> chunks = retriever.search(request.query(), topK);
        return Map.of("chunks", chunks);
    }

    @GetMapping("/admin/knowledge/sources")
    public Map<String, Object> sources() {
        return Map.of("sources", ingestionService.sources());
    }

    @PostMapping("/admin/knowledge/rebuild")
    public Map<String, Object> rebuild() {
        KnowledgeIngestionService.IngestResult result = ingestionService.ingestAll();
        return Map.of("files", result.files(), "chunks", result.chunks(), "failures", result.failures());
    }

    @PostMapping("/admin/knowledge/upload")
    public Map<String, Object> upload(@RequestBody Map<String, String> body) {
        // 控制台上传：{ "filename": "xx.md", "content": "..." }，保存到文档目录并立即摄取
        try {
            String filename = body.getOrDefault("filename", "").trim();
            String content = body.getOrDefault("content", "");
            if (!filename.endsWith(".md") || filename.contains("..") || filename.contains("/")) {
                return Map.of("error", true, "message", "文件名必须是 .md 且不含路径分隔符");
            }
            if (content.isBlank()) {
                return Map.of("error", true, "message", "内容不能为空");
            }
            var root = ingestionService.docsRoot();
            Files.createDirectories(root);
            Path target = root.resolve(filename);
            Files.writeString(target, content);
            int chunks = ingestionService.ingest(target);
            return Map.of("file", filename, "chunks", chunks);
        } catch (Exception e) {
            return Map.of("error", true, "message", e.getMessage());
        }
    }

    @GetMapping("/admin/knowledge/search")
    public Map<String, Object> preview(@RequestParam String query,
                                       @RequestParam(defaultValue = "5") Integer topK) {
        return Map.of("chunks", retriever.search(query, topK));
    }

    @DeleteMapping("/admin/knowledge/source")
    public Map<String, Object> noop() {
        return Map.of("message", "文件级删除请在编辑目录文档后执行 rebuild");
    }
}
