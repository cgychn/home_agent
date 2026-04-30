package com.homeagent.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatServiceMcpHistoryTest {

    private final ChatService service = new ChatService(null, null, null, null, null, null, null, null, null);

    @Test
    void keepsPlainAssistantHistoryUnchanged() {
        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel("这是普通回答。");

        assertThat(messages).hasSize(1);
        assertMessage(messages.get(0), "assistant", "这是普通回答。");
    }

    @Test
    void splitsSingleMcpCallResultAndFinalResponse() {
        String content = "<MCP_CALL>{\"serverCode\":\"server_agent_1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"uptime\"}}</MCP_CALL>\n\n"
                + "MCP_RESULT: {\"exitCode\":0,\"stdout\":\"ok\"}\n\n"
                + "服务器运行正常。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(3);
        assertMessage(messages.get(0), "assistant",
                "<MCP_CALL>{\"serverCode\":\"server_agent_1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"uptime\"}}</MCP_CALL>");
        assertThat(messages.get(1).get("role")).isEqualTo("user");
        assertThat(messages.get(1).get("content")).contains("serverCode: server_agent_1");
        assertThat(messages.get(1).get("content")).contains("toolName: shell_tool");
        assertThat(messages.get(1).get("content")).contains("result(JSON): {\"exitCode\":0,\"stdout\":\"ok\"}");
        assertMessage(messages.get(2), "assistant", "服务器运行正常。");
    }

    @Test
    void preservesOrderForMultipleMcpRounds() {
        String content = "<MCP_CALL>{\"serverCode\":\"s1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"date\"}}</MCP_CALL>\n"
                + "MCP_RESULT: {\"stdout\":\"today\"}\n"
                + "<MCP_CALL>{\"serverCode\":\"s1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"whoami\"}}</MCP_CALL>\n"
                + "MCP_RESULT: {\"stdout\":\"root\"}\n"
                + "完成。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(5);
        assertThat(messages.get(0).get("role")).isEqualTo("assistant");
        assertThat(messages.get(1).get("role")).isEqualTo("user");
        assertThat(messages.get(2).get("role")).isEqualTo("assistant");
        assertThat(messages.get(3).get("role")).isEqualTo("user");
        assertMessage(messages.get(4), "assistant", "完成。");
        assertThat(messages.get(1).get("content")).contains("result(JSON): {\"stdout\":\"today\"}");
        assertThat(messages.get(3).get("content")).contains("result(JSON): {\"stdout\":\"root\"}");
    }

    @Test
    void splitsRejectedMcpCallAndFinalResponse() {
        String content = "<MCP_CALL>{\"serverCode\":\"s1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"rm -rf /tmp/demo\"}}</MCP_CALL>\n"
                + "MCP_REJECTED: {\"serverCode\":\"s1\",\"toolName\":\"shell_tool\",\"arguments\":{\"command\":\"rm -rf /tmp/demo\"}}\n"
                + "用户拒绝执行删除操作。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(3);
        assertThat(messages.get(0).get("role")).isEqualTo("assistant");
        assertThat(messages.get(1).get("role")).isEqualTo("user");
        assertThat(messages.get(1).get("content")).contains("用户已拒绝执行本次 MCP 工具调用");
        assertThat(messages.get(1).get("content")).contains("serverCode: s1");
        assertThat(messages.get(1).get("content")).contains("toolName: shell_tool");
        assertMessage(messages.get(2), "assistant", "用户拒绝执行删除操作。");
    }

    @Test
    void fallsBackToOriginalWhenMcpCallIsMalformed() {
        String content = "<MCP_CALL>{\"serverCode\":\"s1\",\"toolName\":</MCP_CALL>\n"
                + "MCP_RESULT: {\"stdout\":\"ok\"}\n"
                + "完成。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(1);
        assertMessage(messages.get(0), "assistant", content);
    }

    @Test
    void parsesValidSubtaskCall() {
        ChatService.SubtaskCall call = service.parseSubtaskCall(
                "<SUBTASK_CALL>{\"subtaskType\":\"knowledge_analysis\",\"input\":{\"question\":\"为什么端口不可用\"}}</SUBTASK_CALL>");

        assertThat(call).isNotNull();
    }

    @Test
    void rejectsSubtaskCallWithoutType() {
        assertThatThrownBy(() -> service.parseSubtaskCall("<SUBTASK_CALL>{\"input\":{}}</SUBTASK_CALL>"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("subtaskType");
    }

    @Test
    void rejectsSubtaskCallWithNonObjectInput() {
        assertThatThrownBy(() -> service.parseSubtaskCall("<SUBTASK_CALL>{\"subtaskType\":\"knowledge_analysis\",\"input\":[]}</SUBTASK_CALL>"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("input");
    }

    @Test
    void splitsSubtaskCallResultAndFinalResponse() {
        String content = "<SUBTASK_CALL>{\"subtaskType\":\"knowledge_analysis\",\"input\":{\"question\":\"分析 502 常见原因\"}}</SUBTASK_CALL>\n"
                + "SUBTASK_RESULT: {\"stageConclusion\":\"需要结合日志判断\",\"confidence\":\"medium\",\"needServerInfo\":true}\n"
                + "建议先查看服务日志。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(3);
        assertMessage(messages.get(0), "assistant",
                "<SUBTASK_CALL>{\"subtaskType\":\"knowledge_analysis\",\"input\":{\"question\":\"分析 502 常见原因\"}}</SUBTASK_CALL>");
        assertThat(messages.get(1).get("role")).isEqualTo("user");
        assertThat(messages.get(1).get("content")).contains("Subtask 子任务已完成");
        assertThat(messages.get(1).get("content")).contains("subtaskType: knowledge_analysis");
        assertThat(messages.get(1).get("content")).contains("result(JSON): {\"stageConclusion\":\"需要结合日志判断\",\"confidence\":\"medium\",\"needServerInfo\":true}");
        assertMessage(messages.get(2), "assistant", "建议先查看服务日志。");
    }

    @Test
    void fallsBackToOriginalWhenSubtaskCallIsMalformed() {
        String content = "<SUBTASK_CALL>{\"subtaskType\":</SUBTASK_CALL>\n"
                + "SUBTASK_RESULT: {\"stageConclusion\":\"ok\"}\n"
                + "完成。";

        List<Map<String, String>> messages = service.splitAssistantHistoryMessagesForModel(content);

        assertThat(messages).hasSize(1);
        assertMessage(messages.get(0), "assistant", content);
    }

    private void assertMessage(Map<String, String> message, String role, String content) {
        assertThat(message.get("role")).isEqualTo(role);
        assertThat(message.get("content")).isEqualTo(content);
    }
}
