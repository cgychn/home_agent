package com.homeagent.backend.dto;

import javax.validation.constraints.NotBlank;

public class SaveChatSkillRequest {

    @NotBlank(message = "SKILL.md 内容不能为空")
    private String skillMarkdown;

    private String openAiYaml;

    public String getSkillMarkdown() {
        return skillMarkdown;
    }

    public void setSkillMarkdown(String skillMarkdown) {
        this.skillMarkdown = skillMarkdown;
    }

    public String getOpenAiYaml() {
        return openAiYaml;
    }

    public void setOpenAiYaml(String openAiYaml) {
        this.openAiYaml = openAiYaml;
    }
}
