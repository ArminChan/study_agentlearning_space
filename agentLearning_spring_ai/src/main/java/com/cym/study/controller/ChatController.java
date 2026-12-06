package com.cym.study.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "文本问答", description = "Spring AI 调用 DeepSeek 的入门接口")
public class ChatController {
    private final ChatClient chatClient;

    public ChatController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @GetMapping("/ai/chat")
    @Operation(summary = "基础文本问答", description = "将用户消息发送给 DeepSeek，返回模型文本。")
    public String chat(@Parameter(description = "发送给模型的消息", example = "只回复：学习环境已连接")
            @RequestParam(name = "message",
            defaultValue = "只回复：学习环境已连接") String message) {
        return chatClient.prompt().user(message).call().content();
    }

    @GetMapping("/ai/chat2")
    @Operation(summary = "带系统提示词的问答", description = "要求模型用一句中文回答，不编造输入中没有的材料。")
    public String chat2(@Parameter(description = "发送给模型的消息", example = "请介绍一下 Spring AI")
            @RequestParam(name = "message",
            defaultValue = "只回复：学习环境已连接") String message) {

        return chatClient.prompt()
                .system("你是学习助手，只用一句中文回答。")
                .user(message)
                .call().content();

    }
}
