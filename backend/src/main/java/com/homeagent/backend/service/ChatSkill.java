package com.homeagent.backend.service;

import java.util.ArrayList;
import java.util.List;

public class ChatSkill {

    private String key;
    private String name;
    private String description;
    private String systemPrompt;
    private String shortDescription;
    private String iconSmall;
    private String iconLarge;
    private String defaultPrompt;
    private List<String> keywords = new ArrayList<String>();

    public ChatSkill() {
    }

    public ChatSkill(String key, String name, String description, String systemPrompt, List<String> keywords) {
        this.key = key;
        this.name = name;
        this.description = description;
        this.systemPrompt = systemPrompt;
        this.keywords = keywords;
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

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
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

    public List<String> getKeywords() {
        return keywords;
    }

    public void setKeywords(List<String> keywords) {
        this.keywords = keywords;
    }
}
