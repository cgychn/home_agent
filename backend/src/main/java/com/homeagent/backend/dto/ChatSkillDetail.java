package com.homeagent.backend.dto;

public class ChatSkillDetail {

    private String key;
    private String name;
    private String description;
    private String directoryName;
    private String skillMarkdown;
    private String openAiYaml;

    public ChatSkillDetail() {
    }

    public ChatSkillDetail(String key, String name, String description, String directoryName, String skillMarkdown, String openAiYaml) {
        this.key = key;
        this.name = name;
        this.description = description;
        this.directoryName = directoryName;
        this.skillMarkdown = skillMarkdown;
        this.openAiYaml = openAiYaml;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDirectoryName() {
        return directoryName;
    }

    public void setDirectoryName(String directoryName) {
        this.directoryName = directoryName;
    }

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
