package com.cym.study.controller;

import com.cym.study.tool.DemoCaseTools;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "工具调用入门", description = "用 PostgreSQL 案件材料查询学习 Spring AI @Tool")
public class ToolDemoController {
    private final ChatClient chatClient;
    private final DemoCaseTools demoCaseTools;

    public ToolDemoController(ChatClient.Builder builder, DemoCaseTools demoCaseTools) {
        this.chatClient = builder.build();
        this.demoCaseTools = demoCaseTools;
    }

    @GetMapping(value = "/ai/tool-demo", produces = MediaType.TEXT_PLAIN_VALUE + ";charset=UTF-8")
    @Operation(summary = "工具调用最小案例", description = "向 DeepSeek 提供 lookupDemoCase 工具，"
            + "由模型请求工具，Java 校验参数与案件归属后查询 PostgreSQL 并回传结果。"
            + "是否调用以工具日志或断点为准。")
    public String chat(
            @Parameter(description = "向模型提出的问题", example = "请调用工具查询 CASE-001 的材料，并根据结果回答。")
            @RequestParam(name = "message", defaultValue = "请调用工具查询 CASE-001 的材料，并根据结果回答。")
            String message) {
        return chatClient.prompt()
                .system("你是工具调用学习助手。涉及案件材料时，先调用 lookupDemoCase，"
                        + "再依据工具结果用中文回答；未找到或参数错误时如实说明，不编造材料。"
                        + "非案件问题可以直接回答。")
                .user(message)
                // 只为本次请求提供工具；此处没有直接调用 lookupDemoCase 方法。
                .tools(demoCaseTools)
                .call()
                .content();
    }
}
