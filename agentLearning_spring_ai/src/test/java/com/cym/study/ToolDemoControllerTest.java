package com.cym.study;

import java.util.List;
import java.util.Optional;

import com.cym.study.controller.ToolDemoController;
import com.cym.study.tool.DemoCaseTools;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ToolDemoControllerTest {
    private ChatModel model;
    private CaseMaterialQuery query;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        model = mock(ChatModel.class);
        // 模拟真实 DeepSeek 的工具选项；普通 ChatOptions 无法承载工具回调。
        when(model.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        query = mock(CaseMaterialQuery.class);
        mvc = MockMvcBuilders.standaloneSetup(new ToolDemoController(
                ChatClient.builder(model), new DemoCaseTools(query))).build();
    }

    @Test
    void defaultQuestionExecutesToolAndReturnsFinalModelAnswer() throws Exception {
        when(query.findProvidedMaterials("CASE-001")).thenReturn(Optional.of(List.of("MAT_A")));
        when(model.call(any(Prompt.class))).thenReturn(
                toolRequest("CASE-001"), reply(new AssistantMessage("CASE-001 已登记 MAT_A。")));

        mvc.perform(get("/ai/tool-demo"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("CASE-001 已登记 MAT_A。"));

        assertToolResultWasReturnedToModel("CASE-001", "FOUND：", "[MAT_A]");
    }

    @Test
    void passesRequestedCaseThroughToolAndReturnsDatabaseMaterialsToModel() throws Exception {
        when(query.findProvidedMaterials("CASE-005"))
                .thenReturn(Optional.of(List.of("MAT_A", "MAT_C")));
        when(model.call(any(Prompt.class))).thenReturn(
                toolRequest("CASE-005"), reply(new AssistantMessage("CASE-005 已登记 MAT_A 和 MAT_C。")));

        mvc.perform(get("/ai/tool-demo").param("message", "请查询 CASE-005 的材料"))
                .andExpect(status().isOk())
                .andExpect(content().string("CASE-005 已登记 MAT_A 和 MAT_C。"));

        assertToolResultWasReturnedToModel("CASE-005", "FOUND：", "[MAT_A, MAT_C]");
    }

    @Test
    void returnsEmptyMaterialsToModelWithoutReportingMissingCase() throws Exception {
        when(query.findProvidedMaterials("CASE-006")).thenReturn(Optional.of(List.of()));
        when(model.call(any(Prompt.class))).thenReturn(
                toolRequest("CASE-006"), reply(new AssistantMessage("CASE-006 暂无登记材料。")));

        mvc.perform(get("/ai/tool-demo").param("message", "查询 CASE-006"))
                .andExpect(status().isOk());

        assertToolResultWasReturnedToModel("CASE-006", "FOUND：", "暂无登记材料");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CASE-007", "CASE-999"})
    void returnsNotFoundToolResultForInaccessibleOrMissingCase(String caseId) throws Exception {
        when(query.findProvidedMaterials(caseId)).thenReturn(Optional.empty());
        when(model.call(any(Prompt.class))).thenReturn(
                toolRequest(caseId), reply(new AssistantMessage("未找到可访问的案件。")));

        mvc.perform(get("/ai/tool-demo").param("message", "查询 " + caseId))
                .andExpect(status().isOk())
                .andExpect(content().string("未找到可访问的案件。"));

        assertToolResultWasReturnedToModel(caseId, "NOT_FOUND：", "未找到");
    }

    @Test
    void doesNotQueryDatabaseWhenModelDoesNotRequestTool() throws Exception {
        when(model.call(any(Prompt.class))).thenReturn(reply(new AssistantMessage("你好！")));

        mvc.perform(get("/ai/tool-demo").param("message", "你好"))
                .andExpect(status().isOk())
                .andExpect(content().string("你好！"));

        verify(model).call(any(Prompt.class));
        verifyNoInteractions(query);
    }

    private void assertToolResultWasReturnedToModel(String caseId, String status, String materials) {
        verify(query).findProvidedMaterials(caseId);
        var prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        var responses = prompts.getValue().getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream()).toList();
        assertThat(responses).singleElement().satisfies(response -> {
            assertThat(response.id()).isEqualTo("call-demo");
            assertThat(response.name()).isEqualTo("lookupDemoCase");
            assertThat(response.responseData()).contains(status, materials);
        });
    }

    private ChatResponse toolRequest(String caseId) {
        return reply(AssistantMessage.builder().content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-demo", "function",
                        "lookupDemoCase", "{\"caseId\":\"%s\"}".formatted(caseId))))
                .build());
    }

    private ChatResponse reply(AssistantMessage message) {
        return new ChatResponse(List.of(new Generation(message)));
    }
}
