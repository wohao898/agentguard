package com.agentguard.knowledge;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 知识摄取：以文档目录为准重建索引。文件级幂等（同 source 先删后写），
 * 单文件失败不中断整体，摄取结果可观测。
 */
@Service
public class KnowledgeIngestionService {

    public record IngestResult(int files, int chunks, List<String> failures) {
    }

    private final VectorStore vectorStore;
    private final Path docsDir;
    private final int chunkSize;

    public KnowledgeIngestionService(VectorStore vectorStore,
                                     @Value("${knowledge.docs-dir:./data/docs}") String docsDir,
                                     @Value("${knowledge.rag.chunk-size:600}") int chunkSize) {
        this.vectorStore = vectorStore;
        this.docsDir = Path.of(docsDir);
        this.chunkSize = chunkSize;
    }

    /** 重建全部索引（目录内的 .md 文件，相对路径为 source）。 */
    public synchronized IngestResult ingestAll() {
        List<String> failures = new java.util.ArrayList<>();
        int files = 0;
        int chunks = 0;
        try (Stream<Path> stream = Files.walk(docsDir)) {
            var markdowns = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".md"))
                    .toList();
            for (Path file : markdowns) {
                try {
                    chunks += ingest(file);
                    files++;
                } catch (Exception e) {
                    failures.add(file.getFileName() + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            failures.add("遍历目录失败: " + e.getMessage());
        }
        return new IngestResult(files, chunks, failures);
    }

    /** 摄取单个文件；同 source 幂等重灌。返回产生的 chunk 数。 */
    public synchronized int ingest(Path file) throws IOException {
        String relative = docsDir.relativize(file).toString().replace('\\', '/');
        String content = Files.readString(file);
        List<String> sections = MarkdownChunker.chunk(content, chunkSize);
        // 文件级幂等：先删后写
        try {
            Filter.Expression filter = new FilterExpressionBuilder().eq("source", relative).build();
            vectorStore.delete(filter);
        } catch (Exception ignored) {
            // 首次摄取时可能尚无该 source
        }
        String category = relative.contains("/") ? relative.substring(0, relative.lastIndexOf('/')) : "general";
        String title = relative.substring(relative.lastIndexOf('/') + 1).replace(".md", "");
        List<Document> documents = new java.util.ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            documents.add(new Document(sections.get(i), Map.of(
                    "source", relative,
                    "category", category,
                    "title", title,
                    "chunk_index", i)));
        }
        if (!documents.isEmpty()) {
            vectorStore.add(documents);
        }
        return documents.size();
    }

    public List<String> sources() {
        try (Stream<Path> stream = Files.walk(docsDir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".md"))
                    .map(p -> docsDir.relativize(p).toString().replace('\\', '/'))
                    .sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** 文档根目录（供管理端上传写文件）。 */
    public Path docsRoot() {
        return docsDir;
    }
}
