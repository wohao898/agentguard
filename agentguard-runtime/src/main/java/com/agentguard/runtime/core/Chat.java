package com.agentguard.runtime.core;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.List;

/** 单轮 LLM 调用极简封装（与团队导购项目 Chat.ask 语义一致）。 */
public final class Chat {

    private Chat() {
    }

    public static String ask(ChatModel chatModel, String system, String user) {
        var response = chatModel.call(new Prompt(
                List.of(new SystemMessage(system), new UserMessage(user))));
        return response.getResult().getOutput().getText() == null
                ? "" : response.getResult().getOutput().getText();
    }
}
