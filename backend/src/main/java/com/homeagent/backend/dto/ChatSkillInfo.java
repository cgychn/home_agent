package com.homeagent.backend.dto;

public class ChatSkillInfo {

    private String key;
    private String name;
    private String description;
    private String shortDescription;
    private String iconSmall;
    private String iconLarge;
    private String defaultPrompt;

    public ChatSkillInfo() {
    }

    public ChatSkillInfo(String key, String name, String description) {
        this.key = key;
        this.name = name;
        this.description = description;
    }

    public ChatSkillInfo(String key, String name, String description, String shortDescription, String iconSmall, String iconLarge, String defaultPrompt) {
        this.key = key;
        this.name = name;
        this.description = description;
        this.shortDescription = shortDescription;
        this.iconSmall = iconSmall;
        this.iconLarge = iconLarge;
        this.defaultPrompt = defaultPrompt;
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

    public String getShortDescription() {
        return shortDescription;
    }

    public void setShortDescription(String shortDescription) {
        this.shortDescription = shortDescription;
    }

    public String getIconSmall() {
        return iconSmall;
    }

    public void setIconSmall(String iconSmall) {
        this.iconSmall = iconSmall;
    }

    public String getIconLarge() {
        return iconLarge;
    }

    public void setIconLarge(String iconLarge) {
        this.iconLarge = iconLarge;
    }

    public String getDefaultPrompt() {
        return defaultPrompt;
    }

    public void setDefaultPrompt(String defaultPrompt) {
        this.defaultPrompt = defaultPrompt;
    }
}
