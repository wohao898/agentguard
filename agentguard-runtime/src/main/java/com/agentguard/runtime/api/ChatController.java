package com.agentguard.runtime.api;

import com.agentguard.runtime.agent.AgentRunner;
import com.agentguard.runtime.api.dto.ApprovalDecisionRequest;
import com.agentguard.runtime.api.dto.ChatRequest;
import com.agentguard.runtime.api.dto.ChatResponse;
import com.agentguard.runtime.security.JwtVerifyInterceptor;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

/** 对话与人工审批接口。SSE 按图节点推送阶段事件（memory/route/retrieve/thinking/tool/guard）。 */
@RestController
@RequestMapping("/api")
public class ChatController {

    private final AgentRunner runner;

    public ChatController(AgentRunner runner) {
        this.runner = runner;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestAttribute(JwtVerifyInterceptor.ATTR_USER_ID) long userId,
                             @Valid @RequestBody ChatRequest request) {
        return runner.chat(userId, request.conversationId(), request.message());
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestAttribute(JwtVerifyInterceptor.ATTR_USER_ID) long userId,
                             @RequestParam String conversationId,
                             @RequestParam String message) {
        SseEmitter emitter = new SseEmitter(120_000L);
        runner.stream(userId, conversationId, message).subscribe(
                event -> {
                    try {
                        emitter.send(SseEmitter.event().name(event.type())
                                .data(com.agentguard.runtime.api.JsonUtil.write(event)));
                    } catch (IOException e) {
                        emitter.completeWithError(e);
                    }
                },
                emitter::completeWithError,
                emitter::complete);
        return emitter;
    }

    @GetMapping("/approvals/pending")
    public ChatResponse pending(@RequestAttribute(JwtVerifyInterceptor.ATTR_USER_ID) long userId,
                                @RequestParam String conversationId) {
        return runner.pending(userId, conversationId);
    }

    @PostMapping("/approvals/decide")
    public ChatResponse decide(@RequestAttribute(JwtVerifyInterceptor.ATTR_USER_ID) long userId,
                               @RequestBody ApprovalDecisionRequest request) {
        return runner.decide(userId, request);
    }
}
