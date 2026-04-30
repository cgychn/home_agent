package com.homeagent.backend.dto;

import com.homeagent.backend.domain.ModelProviderType;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

public class CreateModelProviderRequest {

    @NotBlank
    private String name;

    @NotNull
    private ModelProviderType type;

    private String code;
    private String baseUrl;
    private String apiKey;
    private String remark;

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

    public void setType(String type) {
        this.type = ModelProviderType.fromValue(type);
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
}
