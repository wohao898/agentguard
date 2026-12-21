package com.agentguard.runtime.agent;

import com.agentguard.governance.trusted.TrustedContext;
import com.agentguard.runtime.api.dto.ApprovalDecisionRequest;
import com.agentguard.runtime.api.dto.ChatResponse;
import com.agentguard.runtime.conversation.ConversationRepository;
import com.agentguard.runtime.workflow.OrchestrationRegistry;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata.ToolFeedback;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata.ToolFeedback.FeedbackResult;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Agent 应用层（改编自团队导购项目的 AgentRunner）：
 * 校验会话归属 → 组装可信运行配置 → 区分“已回答”与“待审批”两种结束状态；
 * 流式接口按图节点推送阶段事件，结束后根据检查点判定最终状态。
 */
@Service
public class AgentRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentRunner.class);

    public static final String TYPE_STAGE = "stage";
    public static final String TYPE_DONE = "done";
    public static final String STAGE_MEMORY = "memory";
    public static final String STAGE_ROUTE = "route";
    public static final String STAGE_RETRIEVE = "retrieve";
    public static final String STAGE_THINKING = "thinking";
    public static final String STAGE_TOOL = "tool";
    public static final String STAGE_GUARD = "guard";

    private final OrchestrationRegistry orchestration;
    private final ConversationRepository conversations;

    public AgentRunner(OrchestrationRegistry orchestration, ConversationRepository conversations) {
        this.orchestration = orchestration;
        this.conversations = conversations;
    }

    public ChatResponse chat(long userId, String conversationId, String message) {
        var conversation = conversations.resolveOrCreate(conversationId, userId, message);
        var config = TrustedContext.config(conversation.id(), userId);
        requireNoPendingApproval(config);
        NodeOutput output = run(() -> orchestration.graph()
                .invokeAndGetOutput(Map.of(OrchestrationRegistry.INPUT, message), config))
                .orElseThrow(AgentRunner::noOutput);
        conversations.touch(conversation.id());
        return toResponse(conversation.id(), output);
    }

    public Flux<StreamEvent> stream(long userId, String conversationId, String message) {
        var conversation = conversations.resolveOrCreate(conversationId, userId, message);
        var config = TrustedContext.config(conversation.id(), userId);
        requireNoPendingApproval(config);
        Flux<StreamEvent> progress = run(() -> orchestration.graph()
                .stream(Map.of(OrchestrationRegistry.INPUT, message), config))
                .mapNotNull(output -> stageOf(output.node()))
                .distinctUntilChanged()
                .map(stage -> new StreamEvent(TYPE_STAGE, stage, null));
        return progress.concatWith(Flux.defer(() -> {
            ChatResponse last = latest(conversation.id(), userId);
            conversations.touch(conversation.id());
            return Mono.just(new StreamEvent(TYPE_DONE, null, last));
        }));
    }

    public ChatResponse pending(long userId, String conversationId) {
        return owned(conversationId, userId, config -> orchestration.graph().getPendingInterruption(config)
                .<ChatResponse>map(interruption -> pendingOf(conversationId, interruption))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "当前没有待审批的操作")));
    }

    public ChatResponse decide(long userId, ApprovalDecisionRequest request) {
        return owned(request.conversationId(), userId, config -> {
            InterruptionMetadata pending = orchestration.graph().getPendingInterruption(config)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "当前没有待审批的操作"));
            var feedback = InterruptionMetadata.builder(pending)
                    .toolFeedbacks(decisions(pending, request.decisions()))
                    .build();
            var resume = RunnableConfig.builder(config).addHumanFeedback(feedback).build();
            conversations.touch(request.conversationId());
            NodeOutput output = run(() -> orchestration.graph().invokeAndGetOutput(Map.of(), resume))
                    .orElseThrow(AgentRunner::noOutput);
            return toResponse(request.conversationId(), output);
        });
    }

    private List<ToolFeedback> decisions(InterruptionMetadata pending,
                                         List<ApprovalDecisionRequest.Decision> requested) {
        Map<String, ToolFeedback> waiting = pending.toolFeedbacks().stream()
                .collect(Collectors.toMap(ToolFeedback::getId, Function.identity()));
        List<ToolFeedback> result = new ArrayList<>();
        for (ApprovalDecisionRequest.Decision decision : requested) {
            ToolFeedback call = waiting.get(decision.callId());
            if (call == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未知的待审批调用：" + decision.callId());
            }
            FeedbackResult outcome = switch (decision.decision() == null ? "" : decision.decision().toUpperCase()) {
                case "APPROVE" -> FeedbackResult.APPROVED;
                case "REJECT" -> FeedbackResult.REJECTED;
                case "EDIT" -> FeedbackResult.EDITED;
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未知决策：" + decision.decision());
            };
            if (!call.getAllowedDecisions().contains(outcome)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "该调用不支持决策：" + decision.decision());
            }
            var builder = ToolFeedback.builder(call).result(outcome);
            if (outcome == FeedbackResult.EDITED) {
                if (decision.arguments() == null || decision.arguments().isBlank()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "修改参数时 arguments 不能为空");
                }
                builder.arguments(decision.arguments());
            }
            if (outcome == FeedbackResult.REJECTED && decision.reason() != null && !decision.reason().isBlank()) {
                builder.description(decision.reason());
            }
            result.add(builder.build());
        }
        if (result.size() != waiting.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "每个待审批调用都需要一条决策");
        }
        return result;
    }

    private ChatResponse latest(String conversationId, long userId) {
        var config = TrustedContext.config(conversationId, userId);
        return orchestration.graph().getPendingInterruption(config)
                .<ChatResponse>map(interruption -> pendingOf(conversationId, interruption))
                .orElseGet(() -> {
                    String answer = "";
                    try {
                        answer = Objects.requireNonNullElse(orchestration.graph().getState(config)
                                .state().value(OrchestrationRegistry.ANSWER, ""), "");
                    } catch (Exception e) {
                        log.warn("读取会话最终状态失败 conversationId={}", conversationId, e);
                    }
                    return ChatResponse.answered(conversationId, answer, null);
                });
    }

    private ChatResponse toResponse(String conversationId, NodeOutput output) {
        if (output instanceof InterruptionMetadata interruption) {
            return pendingOf(conversationId, interruption);
        }
        OverAllState state = output.state();
        return ChatResponse.answered(conversationId,
                Objects.requireNonNullElse(state.value(OrchestrationRegistry.ANSWER, ""), ""),
                state.value(OrchestrationRegistry.GUARD_STATUS, String.class).orElse(null));
    }

    private void requireNoPendingApproval(RunnableConfig config) {
        if (orchestration.graph().getPendingInterruption(config).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "当前会话有待审批的操作，请先处理");
        }
    }

    private static ChatResponse pendingOf(String conversationId, InterruptionMetadata interruption) {
        List<ChatResponse.PendingApproval> approvals = interruption.toolFeedbacks().stream()
                .map(call -> new ChatResponse.PendingApproval(
                        interruption.interruptionId().orElse(null),
                        call.getId(), call.getName(), call.getArguments(), call.getDescription()))
                .toList();
        return ChatResponse.pending(conversationId, approvals);
    }

    private ChatResponse owned(String conversationId, long userId,
                               Function<RunnableConfig, ChatResponse> action) {
        var conversation = conversations.findOwned(conversationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "会话不存在或无权访问"));
        return action.apply(TrustedContext.config(conversation.id(), userId));
    }

    static String stageOf(String node) {
        if (node == null) {
            return null;
        }
        if (node.startsWith("_AGENT_TOOL")) {
            return STAGE_TOOL;
        }
        if (node.startsWith("_AGENT_MODEL")) {
            return STAGE_THINKING;
        }
        return switch (node) {
            case "prepare" -> STAGE_MEMORY;
            case "classify" -> STAGE_ROUTE;
            case "knowledge_worker" -> STAGE_RETRIEVE;
            case "compose", "chitchat", "business_agent" -> STAGE_THINKING;
            case "output_guard" -> STAGE_GUARD;
            default -> null;
        };
    }

    private static <T> T run(ThrowingSupplier<T> action) {
        try {
            return action.get();
        } catch (GraphRunnerException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Agent 执行失败：" + e.getMessage());
        }
    }

    private static ResponseStatusException noOutput() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Agent 没有返回结果");
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws GraphRunnerException;
    }

    public record StreamEvent(String type, String node, ChatResponse response) {
    }
}
