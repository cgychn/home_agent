package com.homeagent.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Scanner;

@Service
public class SystemPromptTemplateService {

    private final Logger logger = LoggerFactory.getLogger(SystemPromptTemplateService.class);

    private final Resource chatSystemPromptTemplate;
    private final Resource subtaskSystemPromptTemplate;
    private volatile String cachedChatTemplate;
    private volatile String cachedSubtaskTemplate;

    public SystemPromptTemplateService(
            @Value("classpath:system-prompts/chat-system-prompt.md") Resource chatSystemPromptTemplate,
            @Value("classpath:system-prompts/subtask-system-prompt.md") Resource subtaskSystemPromptTemplate) {
        this.chatSystemPromptTemplate = chatSystemPromptTemplate;
        this.subtaskSystemPromptTemplate = subtaskSystemPromptTemplate;
    }

    public String renderChatSystemPrompt(Map<String, String> variables) {
        String rendered = loadChatTemplate();
        if (variables != null) {
            for (Map.Entry<String, String> entry : variables.entrySet()) {
                rendered = rendered.replace("{{" + entry.getKey() + "}}", defaultIfNull(entry.getValue()));
            }
        }
        return rendered.replaceAll("\\{\\{[a-zA-Z0-9_]+}}", "").trim();
    }

    public String renderSubtaskSystemPrompt(Map<String, String> variables) {
        String rendered = loadSubtaskTemplate();
        if (variables != null) {
            for (Map.Entry<String, String> entry : variables.entrySet()) {
                rendered = rendered.replace("{{" + entry.getKey() + "}}", defaultIfNull(entry.getValue()));
            }
        }
        return rendered.replaceAll("\\{\\{[a-zA-Z0-9_]+}}", "").trim();
    }

    private String loadChatTemplate() {
        String template = cachedChatTemplate;
        if (template != null) {
            return template;
        }
        synchronized (this) {
            if (cachedChatTemplate == null) {
                cachedChatTemplate = readTemplate();
            }
            return cachedChatTemplate;
        }
    }

    private String readTemplate() {
        return readTemplate(chatSystemPromptTemplate, "chat");
    }

    private String loadSubtaskTemplate() {
        String template = cachedSubtaskTemplate;
        if (template != null) {
            return template;
        }
        synchronized (this) {
            if (cachedSubtaskTemplate == null) {
                cachedSubtaskTemplate = readTemplate(subtaskSystemPromptTemplate, "subtask");
            }
            return cachedSubtaskTemplate;
        }
    }

    private String readTemplate(Resource resource, String templateName) {
        try {
            InputStream inputStream = resource.getInputStream();
            try {
                Scanner scanner = new Scanner(inputStream, StandardCharsets.UTF_8.name()).useDelimiter("\\A");
                try {
                    return scanner.hasNext() ? scanner.next() : "";
                } finally {
                    scanner.close();
                }
            } finally {
                inputStream.close();
            }
        } catch (IOException ex) {
            logger.warn("Failed to load {} system prompt template, using fallback prompt", templateName, ex);
            if ("subtask".equals(templateName)) {
                return "你是 Home Agent 的 Subtask 分析子任务。你必须使用中文并严格输出 JSON。\n\n"
                        + "{{mcp_tools}}\n\n{{skills}}\n\n主流程交给你的任务：\n{{SUBTASK_INPUT_JSON}}";
            }
            return "你是 Home Agent，一个面向服务器运维场景的助手。\n"
                    + "你必须用中文回答，内容要具体、可执行，并明确区分观察性建议和会修改系统状态的操作。\n\n"
                    + "{{servers}}\n\n{{mcp_tools}}\n\n{{skills}}";
        }
    }

    private String defaultIfNull(String value) {
        return value == null ? "" : value;
    }
}
