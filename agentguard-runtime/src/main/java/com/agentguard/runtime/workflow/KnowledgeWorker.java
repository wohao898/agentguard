package com.agentguard.runtime.workflow;

import com.agentguard.runtime.config.RuntimeProperties;
import com.agentguard.runtime.core.Chat;
import com.alibaba.cloud.ai.graph.CompileConfig;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.KeyStrategy;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.alibaba.cloud.ai.graph.StateGraph.END;
import static com.alibaba.cloud.ai.graph.StateGraph.START;
import static com.alibaba.cloud.ai.graph.action.AsyncEdgeAction.edge_async;
import static com.alibaba.cloud.ai.graph.action.AsyncNodeAction.node_async;

/**
 * 知识问答 Worker 子图：retrieve → grade →(不足) rewrite → retrieve … → compose。
 * 作为独立 StateGraph 构建并编译，由主图的包装节点调用（子图组合）。
 * 检索控制环需要程序化访问检索服务，因此走知识服务内部 REST；同一检索能力
 * 也以 MCP 工具（knowledge_search）暴露给业务 Agent，两路复用同一实现。
 */
@Component
public class KnowledgeWorker {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeWorker.class);

    public record Chunk(String source, String title, String text, double score) {
    }

    public record Result(List<Chunk> chunks, boolean sufficient, int attempts) {
    }

    static final String QUERY = "query";
    static final String ATTEMPT = "attempt";
    static final String CHUNKS = "chunks";
    static final String SUFFICIENT = "sufficient";
    static final String FEEDBACK = "feedback";
    static final String DRAFT = "draft_answer";

    private final ChatModel chatModel;
    private final RestClient knowledge;
    private final CompiledGraph graph;

    public KnowledgeWorker(ChatModel chatModel, RuntimeProperties properties) {
        this.chatModel = chatModel;
        this.knowledge = RestClient.builder().baseUrl(properties.getKnowledgeBaseUrl()).build();
        this.graph = compile(properties);
    }

    /** 主图包装节点调用入口。 */
    public Result run(String question, int maxAttempts) {
        Map<String, Object> input = new HashMap<>();
        input.put(QUERY, question);
        input.put(ATTEMPT, 0);
        try {
            var state = graph.invoke(input, RunnableConfig.builder().build()).orElseThrow();
            List<Chunk> chunks = toChunks(state.value(CHUNKS, List.of()));
            return new Result(chunks, Boolean.TRUE.equals(state.value(SUFFICIENT, Boolean.class).orElse(false)),
                    state.value(ATTEMPT, Integer.class).orElse(0));
        } catch (Exception e) {
            log.warn("知识子图执行失败 query={} err={}", question, e.getMessage());
            return new Result(List.of(), false, 0);
        }
    }

    private Map<String, Object> retrieve(OverAllState state) {
        String query = text(state, QUERY);
        try {
            List<Chunk> chunks = knowledge.post()
                    .uri("/api/internal/search")
                    .body(Map.of("query", query, "topK", 5))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return Map.of(CHUNKS, chunks == null ? List.of() : chunks, SUFFICIENT, false);
        } catch (Exception e) {
            log.warn("知识服务检索失败 query={} err={}", query, e.getMessage());
            return Map.of(CHUNKS, List.of(), SUFFICIENT, false);
        }
    }

    private Map<String, Object> grade(OverAllState state) {
        List<Chunk> chunks = toChunks(state.value(CHUNKS, List.of()));
        if (chunks.isEmpty()) {
            return Map.of(SUFFICIENT, false, FEEDBACK, "没有检索到任何资料");
        }
        String evidence = evidenceText(chunks);
        String[] lines = Chat.ask(chatModel, """
                你是检索质量评估器。判断【资料】是否足以回答【问题】。
                输出两行：第一行 SUFFICIENT 或 INSUFFICIENT；第二行给出不足原因（第一行为 INSUFFICIENT 时）。
                """, "【问题】\n" + text(state, QUERY) + "\n\n【资料】\n" + evidence).strip().split("\n", 2);
        boolean sufficient = lines[0].strip().toUpperCase().startsWith("SUFFICIENT");
        return Map.of(SUFFICIENT, sufficient, FEEDBACK, lines.length > 1 ? lines[1].strip() : "");
    }

    private Map<String, Object> rewrite(OverAllState state) {
        int attempt = state.value(ATTEMPT, Integer.class).orElse(0);
        String feedback = text(state, FEEDBACK);
        String rewritten = Chat.ask(chatModel, """
                你是查询改写器。根据【不足原因】改写【查询】以提高检索命中率，只输出改写后的查询。
                """, "【查询】\n" + text(state, QUERY) + "\n\n【不足原因】\n" + feedback);
        log.info("查询改写第 {} 次：{} -> {}", attempt + 1, text(state, QUERY), rewritten);
        return Map.of(QUERY, rewritten.strip(), ATTEMPT, attempt + 1);
    }

    private Map<String, Object> compose(OverAllState state) {
        // compose 由主图的统一生成节点完成，子图只负责检索控制环
        return Map.of();
    }

    private CompiledGraph compile(RuntimeProperties properties) {
        try {
            int maxAttempts = Math.max(1, 2);
            return new StateGraph("knowledge_worker", () -> {
                Map<String, KeyStrategy> strategies = new HashMap<>();
                for (String key : List.of(QUERY, ATTEMPT, CHUNKS, SUFFICIENT, FEEDBACK, DRAFT)) {
                    strategies.put(key, new ReplaceStrategy());
                }
                return strategies;
            })
                    .addNode("retrieve", node_async(this::retrieve))
                    .addNode("grade", node_async(this::grade))
                    .addNode("rewrite", node_async(this::rewrite))
                    .addEdge(START, "retrieve")
                    .addEdge("retrieve", "grade")
                    .addConditionalEdges("grade", edge_async(state -> {
                        boolean sufficient = Boolean.TRUE.equals(state.value(SUFFICIENT, Boolean.class).orElse(false));
                        int attempt = state.value(ATTEMPT, Integer.class).orElse(0);
                        return sufficient || attempt + 1 >= maxAttempts ? "done" : "rewrite";
                    }), Map.of("done", END, "rewrite", "rewrite"))
                    .addEdge("rewrite", "retrieve")
                    .compile(CompileConfig.builder().recursionLimit(20).build());
        } catch (GraphStateException e) {
            throw new IllegalStateException("知识子图构建失败", e);
        }
    }

    static String evidenceText(List<Chunk> chunks) {
        StringBuilder evidence = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            Chunk chunk = chunks.get(i);
            evidence.append("[").append(i + 1).append("] 来源：").append(chunk.source())
                    .append(" 标题：").append(chunk.title()).append('\n')
                    .append(chunk.text()).append("\n\n");
        }
        return evidence.toString();
    }

    @SuppressWarnings("unchecked")
    static List<Chunk> toChunks(Object raw) {
        if (raw instanceof List<?> list) {
            return list.stream().filter(Chunk.class::isInstance).map(Chunk.class::cast).toList();
        }
        return List.of();
    }

    private static String text(OverAllState state, String key) {
        return state.value(key, String.class).orElse("");
    }
}
