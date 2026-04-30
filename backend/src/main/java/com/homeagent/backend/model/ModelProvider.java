package com.homeagent.backend.model;

import com.homeagent.backend.domain.ModelProviderType;

import java.util.ArrayList;
import java.util.List;

public class ModelProvider {

    private Long id;
    private String name;
    private ModelProviderType type;
    private String code;
    private String baseUrl;
    private String apiKey;
    private String remark;
    private List<AiModel> models = new ArrayList<AiModel>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ModelProviderType getType() {
        return type;
    }

    public void setType(ModelProviderType type) {
        this.type = type;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public List<AiModel> getModels() {
        return models;
    }

    public void setModels(List<AiModel> models) {
        this.models = models;
    }
}
